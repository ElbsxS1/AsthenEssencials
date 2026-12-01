package br.asthen.essentials.bukkit;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/**
 * The "Mochila" item: only a key to open the backpack. The contents live in backpacks.json, so the item itself holds
 * nothing and can always be given again (join, respawn, /mochila). It is fixed to the player: BackpackItemListener
 * stops it from being dropped, stored, traded or placed.
 */
final class BackpackItem {
    private final AsthenEssentials plugin;
    private final NamespacedKey key;

    BackpackItem(AsthenEssentials plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "backpack_item");
    }

    Material material() {
        Material m = Material.matchMaterial(plugin.getConfig().getString("backpack.item.material", "ENDER_CHEST"));
        return m != null && m.isItem() ? m : Material.ENDER_CHEST;
    }

    private boolean packEnabled() {
        return plugin.getConfig().getBoolean("backpack.pack.enabled", false);
    }

    /** Old copies (made before the pack was switched on, or with another material) are replaced in place. */
    private boolean outdated(ItemStack it) {
        if (it.getType() != material()) return true;
        var meta = it.getItemMeta();
        var current = meta.hasItemModel() ? meta.getItemModel() : null;
        return !java.util.Objects.equals(current, packEnabled() ? BackpackBack.MODEL : null);
    }

    ItemStack create() {
        ItemStack it = new ItemStack(material());
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text("Mochila", NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Botão direito para abrir.", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text("Fica com você: não cai ao morrer e não se perde.", NamedTextColor.DARK_GRAY)
                        .decoration(TextDecoration.ITALIC, false)));
        meta.setMaxStackSize(1);
        if (packEnabled()) meta.setItemModel(BackpackBack.MODEL);
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    boolean is(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    private int count(Player p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (is(it)) n++;
        }
        return n;
    }

    /** Removes every backpack item except the first one (copies never matter: the contents are not in the item). */
    private void dedupe(Player p) {
        var inv = p.getInventory();
        ItemStack[] all = inv.getContents();
        boolean seen = false;
        for (int i = 0; i < all.length; i++) {
            if (!is(all[i])) continue;
            if (seen) inv.setItem(i, null);
            seen = true;
        }
    }

    private void purge(Player p) {
        var inv = p.getInventory();
        ItemStack[] all = inv.getContents();
        for (int i = 0; i < all.length; i++) {
            if (is(all[i])) inv.setItem(i, null);
        }
    }

    /**
     * Makes the inventory match the account: exactly one item for an owner (given again if it went missing), none
     * for anyone else. Returns false when the owner needs the item but the inventory is full.
     */
    boolean ensure(Player p, boolean owns) {
        if (!owns) {
            purge(p);
            return true;
        }
        if (count(p) > 1) dedupe(p);
        if (count(p) == 1) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack it = inv.getItem(i);
                if (is(it) && outdated(it)) inv.setItem(i, create());
            }
            return true;
        }
        return p.getInventory().addItem(create()).isEmpty();
    }
}
