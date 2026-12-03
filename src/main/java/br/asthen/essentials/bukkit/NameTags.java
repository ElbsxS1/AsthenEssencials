package br.asthen.essentials.bukkit;

import br.asthen.essentials.core.Clans;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import br.asthen.essentials.core.Names;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Shows the clan tag before the player's name, like "[OTG] ElbsxS1". Visual only: nothing else changes.
 * The tag may carry colour codes (§6OTG or &6OTG). Chat is drawn per viewer: Bedrock sees the colours, Java sees plain text.
 * The tab list is shared by everyone, so it shows the plain tag.
 */
final class NameTags implements Listener {
    private final AsthenEssentials plugin;
    private final boolean floodgate;

    NameTags(AsthenEssentials plugin) {
        this.plugin = plugin;
        this.floodgate = Bukkit.getPluginManager().getPlugin("floodgate") != null;
    }

    boolean enabled() {
        return plugin.getConfig().getBoolean("tags.enabled", true);
    }

    /** The clan tag of the player, or "" when none. */
    private String tagOf(Player p) {
        Clans.Info i = plugin.clans().infoOf(p.getUniqueId());
        return i == null || i.tag() == null ? "" : i.tag();
    }

    private boolean bedrock(Audience viewer) {
        if (!floodgate || !(viewer instanceof Player p)) return false;
        try {
            return BedrockMenu.isBedrock(p);
        } catch (Throwable t) {
            return false;
        }
    }

    void start() {
        if (!enabled()) return;
        // clan changes (join, leave, new tag) show up within 5 seconds
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAll, 20L, 100L);
    }

    void refreshAll() {
        for (Player p : Bukkit.getOnlinePlayers()) refresh(p);
    }

    private void refresh(Player p) {
        String tag = tagOf(p);
        Component want = tag.isEmpty() ? null : Component.text("[" + Names.plainTag(tag) + "] " + p.getName());
        Component have = p.playerListName();
        if (want == null) {
            if (have != null && !have.equals(Component.text(p.getName()))) p.playerListName(null);
        } else if (!want.equals(have)) {
            p.playerListName(want);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (enabled()) Bukkit.getScheduler().runTask(plugin, () -> refresh(e.getPlayer()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!enabled()) return;
        String tag = tagOf(e.getPlayer());
        if (tag.isEmpty()) return;
        ChatRenderer previous = e.renderer();
        e.renderer((source, name, message, viewer) -> {
            // Bedrock: the tag with its § codes (colours); Java: only the text
            Component prefix = bedrock(viewer)
                    ? LegacyComponentSerializer.legacySection().deserialize("§r[" + tag + "§r] ")
                    : Component.text("[" + Names.plainTag(tag) + "] ");
            return previous.render(source, prefix.append(name), message, viewer);
        });
    }
}
