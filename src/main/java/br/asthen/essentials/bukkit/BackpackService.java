package br.asthen.essentials.bukkit;

import br.asthen.essentials.core.Backpacks;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The permanent backpack. It is NOT an item: it opens from /mochila or the menu, shows a chest, and the contents
 * are kept in backpacks.json. Nothing lives in the player's inventory, so death cannot take anything, and there is
 * nothing to drop, trade or duplicate. Every change is written to disk right after the click (next tick), so a
 * crash cannot bring back an item that was already moved out of the backpack.
 */
final class BackpackService implements Listener {

    static final class Holder implements InventoryHolder {
        final UUID owner;
        private Inventory inventory;

        Holder(UUID owner) {
            this.owner = owner;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final AsthenEssentials plugin;
    private final Backpacks store;
    /** Backpacks open right now (owner -> inventory). Only the owner ever opens their own, one view at a time. */
    private final Map<UUID, Inventory> open = new HashMap<>();
    private final Set<UUID> flushQueued = new HashSet<>();

    BackpackService(AsthenEssentials plugin, Backpacks store) {
        this.plugin = plugin;
        this.store = store;
    }

    int defaultSize() {
        return Backpacks.clamp(plugin.getConfig().getInt("backpack.size", 27));
    }

    boolean owns(Player p) {
        return store.owns(p.getUniqueId());
    }

    /** Grants the backpack to an account. @return the result; the player is told when online. */
    Backpacks.Grant grant(UUID id) {
        Backpacks.Grant r = store.grant(id, defaultSize(), System.currentTimeMillis());
        if (r == Backpacks.Grant.GRANTED) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                if (plugin.backpackItem().ensure(p, true)) {
                    Msg.ok(p, "Você recebeu a Mochila permanente! Botão direito no item para abrir. O que fica nela não se perde ao morrer.");
                } else {
                    Msg.ok(p, "Você comprou a Mochila permanente! Libere um espaço no inventário e use /mochila para pegá-la.");
                }
            }
        }
        return r;
    }

    // ------------------------------------------------------------------ opening
    void open(Player p) {
        if (!store.owns(p.getUniqueId())) {
            Msg.err(p, "Você não tem uma Mochila. Ela é comprada pelo Discord.");
            return;
        }
        Inventory inv = live(p);
        if (inv == null) {
            Msg.err(p, "Não consegui abrir sua mochila. Avise um administrador (nada foi perdido).");
            return;
        }
        p.openInventory(inv);
    }

    /**
     * The one live inventory of this player's backpack: the same object the owner sees, so an admin looking at it
     * (see InspectMenu) and the owner can never work on two different copies. Loaded from disk when nobody has it
     * open. Null when the player has no backpack or its data cannot be read (never an empty stand-in: saving that
     * would overwrite the real contents).
     */
    Inventory live(Player p) {
        UUID id = p.getUniqueId();
        if (!store.owns(id)) return null;
        Inventory inv = open.get(id);
        if (inv == null) {
            Holder holder = new Holder(id);
            inv = Bukkit.createInventory(holder, store.size(id), Component.text("Mochila", NamedTextColor.DARK_PURPLE));
            holder.inventory = inv;
            try {
                String data = store.data(id);
                if (!data.isEmpty()) {
                    ItemStack[] items = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(data));
                    for (int i = 0; i < items.length && i < inv.getSize(); i++) {
                        if (items[i] != null && !items[i].getType().isAir()) inv.setItem(i, items[i]);
                    }
                }
            } catch (RuntimeException e) {
                // unreadable data: do NOT open an empty backpack (the next save would overwrite the real contents)
                plugin.getLogger().severe("Mochila de " + p.getName() + " ilegível, não foi aberta: " + e);
                return null;
            }
            open.put(id, inv);
        }
        return inv;
    }

    int sizeOf(UUID id) {
        return store.size(id);
    }

    /** Writes the live backpack of this player to disk right now (used after an admin takes an item). */
    void persist(UUID id) {
        flush(id);
    }

    // ------------------------------------------------------------------ saving
    /** Writes what is in the open backpack of this player to disk right now. */
    private void flush(UUID id) {
        Inventory inv = open.get(id);
        if (inv == null) return;
        ItemStack[] items = inv.getContents();
        boolean empty = true;
        for (ItemStack it : items) {
            if (it != null && !it.getType().isAir()) {
                empty = false;
                break;
            }
        }
        String data = empty ? "" : Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(items));
        try {
            store.setData(id, data);
        } catch (RuntimeException e) {
            plugin.getLogger().severe("Falha ao salvar a mochila de " + id + ": " + e);
        }
    }

    private void queueFlush(UUID id) {
        if (!flushQueued.add(id)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            flushQueued.remove(id);
            flush(id);
        });
    }

    /** Server shutdown or reload: save and close everything that is open. */
    void shutdown() {
        for (UUID id : Set.copyOf(open.keySet())) {
            Inventory inv = open.get(id);
            flush(id);
            if (inv != null) {
                for (var v : Set.copyOf(inv.getViewers())) v.closeInventory();
            }
        }
        open.clear();
    }

    // ------------------------------------------------------------------ events
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder h) queueFlush(h.owner);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder h) queueFlush(h.owner);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        flush(h.owner);
        // forget the view once nobody has it open any more (the closing player is still listed as a viewer here)
        if (e.getInventory().getViewers().size() <= 1) open.remove(h.owner);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        flush(id);
        open.remove(id);
        flushQueued.remove(id);
    }
}
