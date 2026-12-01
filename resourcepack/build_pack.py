#!/usr/bin/env python3
"""Builds the Ender Backpack packs (original pixel art, drawn here) from scratch.

Outputs (next to this script, in ./dist):
  AsthenEssentials-Pack.zip      Java resource pack (item icon + the Ender Pack 3D model worn on the back)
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


SOURCE = HERE / "source" / "ender_pack"


def back_model():
    """The Ender Pack model (Unlicense, see source/ender_pack/CREDITS.md) pointed at our texture."""
    model = json.loads((SOURCE / "model.json").read_text(encoding="utf-8"))
    model["textures"] = {"1": f"{NS}:item/backpack_back", "particle": "minecraft:block/obsidian"}
    model.pop("groups", None)
    return model


def png(im):
    b = io.BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


def build_java(icon):
    meta = {
        "pack": {
            "description": "AsthenEssentials - Ender Backpack",
            "min_format": 101.0,   # same style/values as the Ender Pack mod for 26.1; max is open-ended
            "max_format": 199.0,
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
        f"assets/{NS}/textures/item/backpack_back.png": (SOURCE / "texture.png").read_bytes(),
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
    icon = make_icon()
    build_java(icon)
    build_bedrock(icon)
    build_mapping()
    # previews to eyeball the art
    icon.resize((256, 256), Image.NEAREST).save(DIST / "preview-icone.png")
    print("ok:", ", ".join(sorted(p.name for p in DIST.iterdir())))


if __name__ == "__main__":
    main()
