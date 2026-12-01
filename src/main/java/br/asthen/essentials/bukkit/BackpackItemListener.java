package br.asthen.essentials.bukkit;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the Mochila item fixed to its owner: it can move around the player's own inventory, but it can never be
 * dropped, put in a chest / ender chest / crafting grid / item frame, placed as a block, or left behind on death.
 * It is handed back on join and respawn, so it also cannot be lost by /clear or a crash.
 */
final class BackpackItemListener implements Listener {
    private final AsthenEssentials plugin;
    private final BackpackItem item;
    private final Map<UUID, Long> lastUse = new HashMap<>();

    BackpackItemListener(AsthenEssentials plugin, BackpackItem item) {
        this.plugin = plugin;
        this.item = item;
    }

    // ------------------------------------------------------------------ using it
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!item.is(e.getItem())) return;
        e.setCancelled(true); // also stops an Ender Chest item from opening the real ender chest
        Player p = e.getPlayer();
        // the off-hand duplicate and Bedrock's double interact: one use per half second
        long now = System.currentTimeMillis();
        Long last = lastUse.put(p.getUniqueId(), now);
        if (last != null && now - last < 500) return;
        plugin.backpacks().open(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (item.is(e.getItemInHand())) e.setCancelled(true);
    }

    @EventHandler
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (item.is(p.getInventory().getItemInMainHand()) || item.is(p.getInventory().getItemInOffHand())) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ keeping it
    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (!item.is(e.getItemDrop().getItemStack())) return;
        e.setCancelled(true);
        Msg.err(e.getPlayer(), "A Mochila é sua e não pode ser largada.");
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        var view = e.getView();
        var top = view.getTopInventory();
        if (!(e.getWhoClicked() instanceof Player p)) return;
        boolean involved = item.is(e.getCurrentItem()) || item.is(e.getCursor());
        if (!involved && e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
            involved = item.is(p.getInventory().getItem(e.getHotbarButton()));
        }
        if (!involved && e.getClick() == ClickType.SWAP_OFFHAND) involved = item.is(p.getInventory().getItemInOffHand());
        if (!involved) return;

        boolean intoTop = e.getClickedInventory() != null && e.getClickedInventory() == top;
        boolean outside = e.getClickedInventory() == null;
        boolean shiftOut = e.isShiftClick() && top.getType() != InventoryType.CRAFTING; // shift-click sends it to the open container
        boolean drop = e.getClick() == ClickType.DROP || e.getClick() == ClickType.CONTROL_DROP;
        if (intoTop || outside || shiftOut || drop) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (!item.is(e.getOldCursor())) return;
        int topSize = e.getView().getTopInventory().getSize();
        for (int raw : e.getRawSlots()) {
            if (raw < topSize) {
                e.setCancelled(true);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ death, join, respawn
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(item::is); // never dropped: handed back on respawn
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        sync(e.getPlayer(), 1L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        sync(e.getPlayer(), 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastUse.remove(e.getPlayer().getUniqueId());
    }

    /** Gives the item back (or removes strays) a moment after the event, once the inventory is settled. */
    void sync(Player p, long delayTicks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            boolean owns = plugin.backpacks().owns(p);
            if (!item.ensure(p, owns)) {
                Msg.err(p, "Sua Mochila não coube: libere um espaço e use /mochila.");
            }
        }, delayTicks);
    }
}
