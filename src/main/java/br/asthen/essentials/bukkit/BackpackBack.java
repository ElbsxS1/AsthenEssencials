package br.asthen.essentials.bukkit;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Shows the owner's Mochila on their back (Java clients with the resource pack). It is an item display that follows
 * the player's body. Players whose client has not loaded the pack never see it (it would be a "missing model" cube).
 * Bedrock players (Geyser) do not get display entities, so they only see the icon, not the pack on the back.
 */
final class BackpackBack implements Listener {
    static final NamespacedKey MODEL = new NamespacedKey("asthenessentials", "backpack");
    private static final NamespacedKey BACK_MODEL = new NamespacedKey("asthenessentials", "backpack_back");

    private final AsthenEssentials plugin;
    private final NamespacedKey tag;
    private final Map<UUID, ItemDisplay> shown = new HashMap<>();
    /** Players whose client reported the resource pack as loaded. */
    private final Set<UUID> packLoaded = new HashSet<>();
    private BukkitTask task;
    private Method bodyYaw; // LivingEntity#getBodyYaw, looked up by name so a different API level cannot break the build

    BackpackBack(AsthenEssentials plugin) {
        this.plugin = plugin;
        this.tag = new NamespacedKey(plugin, "backpack_back");
        try {
            bodyYaw = LivingEntity.class.getMethod("getBodyYaw");
        } catch (ReflectiveOperationException ignored) {
            bodyYaw = null;
        }
    }

    boolean packEnabled() {
        return plugin.getConfig().getBoolean("backpack.pack.enabled", false);
    }

    private boolean bedrockSees() {
        return plugin.getConfig().getBoolean("backpack.back.bedrock", true);
    }

    private boolean backEnabled() {
        return packEnabled() && plugin.getConfig().getBoolean("backpack.back.enabled", true);
    }

    void start() {
        removeOrphans();
        if (!backEnabled()) return;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 2L);
    }

    void stop() {
        if (task != null) task.cancel();
        task = null;
        for (ItemDisplay d : shown.values()) d.remove();
        shown.clear();
    }

    /** Displays left over from a crash (they are not saved, but be safe after a reload). */
    private void removeOrphans() {
        for (var w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntitiesByClass(ItemDisplay.class)) {
                if (e.getPersistentDataContainer().has(tag, PersistentDataType.BYTE)) e.remove();
            }
        }
    }

    // ------------------------------------------------------------------ per tick
    private boolean wants(Player p) {
        return plugin.backpacks().owns(p) && !p.isDead() && p.getGameMode() != GameMode.SPECTATOR
                && !p.isInvisible() && !p.isSleeping() && !p.isGliding() && !p.isSwimming() && !p.isRiptiding();
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            if (!wants(p)) {
                remove(id);
                continue;
            }
            ItemDisplay d = shown.get(id);
            if (d == null || !d.isValid() || !d.getWorld().equals(p.getWorld())) {
                remove(id);
                d = spawn(p);
                shown.put(id, d);
            }
            place(d, p);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                // Bedrock players get the back model from Geyser (extension + packs), not from our Java pack
                boolean ok = packLoaded.contains(viewer.getUniqueId()) || (bedrockSees() && isBedrock(viewer));
                if (ok && !viewer.canSee(d)) viewer.showEntity(plugin, d);
                if (!ok && viewer.canSee(d)) viewer.hideEntity(plugin, d);
            }
        }
        shown.entrySet().removeIf(en -> {
            if (Bukkit.getPlayer(en.getKey()) != null) return false;
            en.getValue().remove();
            return true;
        });
    }

    private void remove(UUID id) {
        ItemDisplay d = shown.remove(id);
        if (d != null) d.remove();
    }

    private ItemDisplay spawn(Player p) {
        double scale = plugin.getConfig().getDouble("backpack.back.scale", 0.8);
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(BACK_MODEL);
        stack.setItemMeta(meta);
        return p.getWorld().spawn(p.getLocation(), ItemDisplay.class, d -> {
            d.setItemStack(stack);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                    new Vector3f((float) scale, (float) scale, (float) scale), new AxisAngle4f()));
            d.setTeleportDuration(2);
            d.setPersistent(false);
            d.setInvulnerable(true);
            d.setGravity(false);
            d.getPersistentDataContainer().set(tag, PersistentDataType.BYTE, (byte) 1);
            d.setVisibleByDefault(false); // shown only to clients that loaded the pack (see tick)
        });
    }

    private float yawOf(Player p) {
        if (bodyYaw != null) {
            try {
                return ((Number) bodyYaw.invoke(p)).floatValue();
            } catch (ReflectiveOperationException ignored) {
                bodyYaw = null;
            }
        }
        return p.getLocation().getYaw();
    }

    private void place(ItemDisplay d, Player p) {
        var cfg = plugin.getConfig();
        double dist = cfg.getDouble("backpack.back.distance", 0.30);
        double height = cfg.getDouble("backpack.back.height", 1.20) - (p.isSneaking() ? 0.15 : 0.0);
        float yaw = yawOf(p);
        double rad = Math.toRadians(yaw);
        Location base = p.getLocation();
        // Minecraft yaw 0 looks toward +Z; the back is the opposite way
        Location at = base.clone().add(Math.sin(rad) * dist, height, -Math.cos(rad) * dist);
        at.setYaw(yaw + (float) cfg.getDouble("backpack.back.yaw-offset", 180.0));
        at.setPitch(0f);
        d.teleport(at);
    }

    // ------------------------------------------------------------------ resource pack
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        String url = plugin.getConfig().getString("backpack.pack.url", "");
        if (!packEnabled() || url == null || url.isBlank() || isBedrock(p)) return;
        try {
            byte[] hash = hex(plugin.getConfig().getString("backpack.pack.sha1", ""));
            Component prompt = Component.text(plugin.getConfig().getString("backpack.pack.prompt",
                    "Pacote de texturas da Mochila (ícone e mochila nas costas)."));
            if (hash == null) p.setResourcePack(url);
            else p.setResourcePack(url, hash, prompt, plugin.getConfig().getBoolean("backpack.pack.force", false));
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Não consegui enviar o resource pack para " + p.getName() + ": " + ex);
        }
    }

    @EventHandler
    public void onPackStatus(PlayerResourcePackStatusEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> packLoaded.add(id);
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> packLoaded.remove(id);
            default -> { // ACCEPTED / DOWNLOADED: still loading
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        packLoaded.remove(id);
        remove(id);
    }

    static boolean isBedrock(Player p) {
        if (Bukkit.getPluginManager().getPlugin("floodgate") == null) return false;
        try {
            return BedrockMenu.isBedrock(p);
        } catch (Throwable t) {
            return false;
        }
    }

    private static byte[] hex(String s) {
        String h = s == null ? "" : s.strip();
        if (h.length() != 40) return null; // no hash: the client still loads the pack, it just cannot cache it
        byte[] out = new byte[20];
        for (int i = 0; i < 20; i++) out[i] = (byte) Integer.parseInt(h.substring(i * 2, i * 2 + 2), 16);
        return out;
    }
}
