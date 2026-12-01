#!/usr/bin/env python3
"""Builds the Ender Backpack packs (original pixel art, drawn here) from scratch.

Outputs (next to this script, in ./dist):
  AsthenEssentials-Pack.zip      Java resource pack (item icon + 3D backpack worn on the back)
  EnderBackpack-Bedrock.mcpack   Bedrock pack with the item icon, for Geyser's `packs` folder
  geyser/asthenessentials_backpack.json   Geyser custom item mapping (goes in `custom_mappings`)
  AsthenEssentials-Pack.zip.sha1 SHA-1 of the Java pack (for the plugin's backpack.pack.sha1)

Run:  python3 build_pack.py     (needs Pillow)
"""
import hashlib
import io
import json
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
DIST = HERE / "dist"
NS = "asthenessentials"

OUTLINE = (11, 11, 15, 255)
BODY = (28, 28, 34, 255)
FLAP = (37, 37, 45, 255)
PLAIN = (21, 21, 26, 255)
STRAP = (46, 46, 54, 255)
HANDLE = (58, 58, 68, 255)
GOLD = (212, 167, 44, 255)
GOLD_L = (242, 207, 90, 255)
EYE_DARK = (20, 82, 27, 255)
EYE = (70, 200, 90, 255)
EYE_L = (154, 240, 164, 255)
PUPIL = (6, 32, 10, 255)


def eye(px, cx, cy, r_outer, r_inner):
    """A little ender eye: dark green ring, bright green iris, slit pupil, highlight."""
    for y in range(cy - r_outer - 1, cy + r_outer + 2):
        for x in range(cx - r_outer - 1, cx + r_outer + 2):
            d2 = (x - cx) ** 2 + (y - cy) ** 2
            if d2 <= r_outer ** 2:
                px[x, y] = EYE_DARK
            if d2 <= r_inner ** 2:
                px[x, y] = EYE
    px[cx - 1, cy - 1] = EYE_L
    px[cx, cy - 1] = PUPIL
    px[cx, cy] = PUPIL
    px[cx, cy + 1] = PUPIL


def make_icon():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    # handle
    for x in range(6, 10):
        px[x, 1] = HANDLE
    px[5, 2] = HANDLE
    px[10, 2] = HANDLE
    # side pockets
    for y in range(9, 13):
        px[2, y] = OUTLINE
        px[3, y] = PLAIN
        px[12, y] = PLAIN
        px[13, y] = OUTLINE
    # body with outline
    for y in range(3, 15):
        for x in range(3, 13):
            edge = x in (3, 12) or y in (3, 14)
            px[x, y] = OUTLINE if edge else BODY
    # flap
    for y in range(4, 7):
        for x in range(4, 12):
            px[x, y] = FLAP
    for x in range(4, 12):
        px[x, 7] = OUTLINE
    # the eye
    eye(px, 8, 10, 3, 2)
    # gold specks
    for p in [(4, 5), (11, 5), (5, 13), (10, 13), (4, 9), (11, 8)]:
        px[p] = GOLD
    px[7, 5] = GOLD_L
    px[8, 5] = GOLD_L
    return im


def make_back_texture():
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    px = im.load()
    # body north face (0,0)-(8,11)
    d.rectangle([0, 0, 7, 10], fill=BODY)
    for x in range(8):
        px[x, 0] = OUTLINE
        px[x, 10] = OUTLINE
    for y in range(11):
        px[0, y] = OUTLINE
        px[7, y] = OUTLINE
    eye(px, 4, 6, 2, 1)
    px[1, 3] = GOLD
    px[6, 4] = GOLD
    px[2, 9] = GOLD
    px[5, 9] = GOLD
    # flap north face (0,12)-(9,15.5)
    d.rectangle([0, 12, 8, 15], fill=FLAP)
    for x in range(9):
        px[x, 15] = OUTLINE
    for p in [(1, 13), (7, 13), (4, 14)]:
        px[p] = GOLD
    px[3, 13] = GOLD_L
    px[5, 13] = GOLD_L
    # plain black used by every other face (10,0)-(14,4)
    d.rectangle([10, 0, 13, 3], fill=PLAIN)
    # straps (16,0)-(18,4)
    d.rectangle([16, 0, 17, 3], fill=STRAP)
    return im


def face(uv):
    return {"uv": uv, "texture": "#0"}


def back_model():
    plain = [10, 0, 14, 4]
    strap = [16, 0, 18, 4]

    def cube(frm, to, north, other):
        f = {side: face(other) for side in ("east", "south", "west", "up", "down")}
        f["north"] = face(north)
        return {"from": frm, "to": to, "faces": f}

    return {
        "texture_size": [32, 32],
        "textures": {"0": f"{NS}:item/backpack_back", "particle": f"{NS}:item/backpack_back"},
        "elements": [
            cube([4, 2, 6], [12, 13, 10], [0, 0, 8, 11], plain),
            cube([3.5, 10, 5.5], [12.5, 13.5, 10.5], [0, 12, 9, 15.5], plain),
            cube([5, 3, 10], [6.5, 12, 10.8], strap, strap),
            cube([9.5, 3, 10], [11, 12, 10.8], strap, strap),
        ],
    }


def png(im):
    b = io.BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


def build_java(icon, back):
    meta = {
        "pack": {
            "description": "AsthenEssentials - Ender Backpack",
            "min_format": 46,
            "max_format": 999,
        }
    }
    files = {
        "pack.mcmeta": json.dumps(meta, indent=2),
        "pack.png": png(icon.resize((64, 64), Image.NEAREST)),
        f"assets/{NS}/items/backpack.json": json.dumps(
            {"model": {"type": "minecraft:model", "model": f"{NS}:item/backpack"}}, indent=2),
        f"assets/{NS}/items/backpack_back.json": json.dumps(
            {"model": {"type": "minecraft:model", "model": f"{NS}:item/backpack_back"}}, indent=2),
        f"assets/{NS}/models/item/backpack.json": json.dumps(
            {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/backpack"}}, indent=2),
        f"assets/{NS}/models/item/backpack_back.json": json.dumps(back_model(), indent=2),
        f"assets/{NS}/textures/item/backpack.png": png(icon),
        f"assets/{NS}/textures/item/backpack_back.png": png(back),
    }
    out = DIST / "AsthenEssentials-Pack.zip"
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in files.items():
            info = zipfile.ZipInfo(name, date_time=(2026, 1, 1, 0, 0, 0))  # fixed date: same bytes every build
            z.writestr(info, data)
    (DIST / "AsthenEssentials-Pack.zip.sha1").write_text(hashlib.sha1(out.read_bytes()).hexdigest() + "\n")


def build_bedrock(icon):
    manifest = {
        "format_version": 2,
        "header": {
            "name": "Ender Backpack (AsthenEssentials)",
            "description": "Icone da Mochila para jogadores Bedrock (Geyser)",
            "uuid": "5b0d2c1e-7a3f-4c68-9e21-a4d7c3b8f001",
            "version": [1, 0, 0],
            "min_engine_version": [1, 20, 0],
        },
        "modules": [{
            "type": "resources",
            "uuid": "8c4e9a52-1d6b-4f37-b0a8-e2f5d9c7a002",
            "version": [1, 0, 0],
        }],
    }
    item_texture = {
        "resource_pack_name": NS,
        "texture_name": "atlas.items",
        "texture_data": {"ender_backpack": {"textures": "textures/items/ender_backpack"}},
    }
    files = {
        "manifest.json": json.dumps(manifest, indent=2),
        "pack_icon.png": png(icon.resize((128, 128), Image.NEAREST)),
        "textures/item_texture.json": json.dumps(item_texture, indent=2),
        "textures/items/ender_backpack.png": png(icon),
    }
    with zipfile.ZipFile(DIST / "EnderBackpack-Bedrock.mcpack", "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in files.items():
            z.writestr(zipfile.ZipInfo(name, date_time=(2026, 1, 1, 0, 0, 0)), data)


def build_mapping(base_item="minecraft:ender_chest"):
    mapping = {
        "format_version": 2,
        "items": {
            base_item: [{
                "type": "definition",
                "model": f"{NS}:backpack",
                "bedrock_identifier": f"{NS}:ender_backpack",
                "display_name": "Mochila",
                "bedrock_options": {"icon": "ender_backpack", "allow_offhand": True},
            }]
        },
    }
    out = DIST / "geyser"
    out.mkdir(parents=True, exist_ok=True)
    (out / "asthenessentials_backpack.json").write_text(json.dumps(mapping, indent=2) + "\n")


def main():
    DIST.mkdir(exist_ok=True)
    icon, back = make_icon(), make_back_texture()
    build_java(icon, back)
    build_bedrock(icon)
    build_mapping()
    # previews to eyeball the art
    icon.resize((256, 256), Image.NEAREST).save(DIST / "preview-icone.png")
    back.resize((512, 512), Image.NEAREST).save(DIST / "preview-textura-costas.png")
    print("ok:", ", ".join(sorted(p.name for p in DIST.iterdir())))


if __name__ == "__main__":
    main()
