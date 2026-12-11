package br.asthen.essentials.bukkit;

import br.asthen.essentials.core.Clans;
import br.asthen.essentials.core.Ranks;
import br.asthen.essentials.core.Names;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Shows the clan tag before the player's name, like "[OTG]<ElbsxS1> oi" in the chat (the tag stands outside the
 * angle brackets) and "[OTG] ElbsxS1" in the player list. Visual only: nothing else changes.
 * The tag carries Minecraft colour/format codes (§6OTG, §l bold, or the same with &). Everybody sees them, Java and Bedrock.
 * Like the codes in Bedrock, a format code (§l bold, §o italic, §n underline, §m strike, §k obfuscated) lasts until §r,
 * even when a colour code comes after it, so "§l§6OTG" and "§6§lOTG" are both gold and bold.
 */
final class NameTags implements Listener {
    private final AsthenEssentials plugin;

    NameTags(AsthenEssentials plugin) {
        this.plugin = plugin;
    }

    boolean enabled() {
        return plugin.getConfig().getBoolean("tags.enabled", true);
    }

    /** The clan tag of the player, or "" when none. */
    private String tagOf(Player p) {
        Clans.Info i = plugin.clans().infoOf(p.getUniqueId());
        return i == null || i.tag() == null ? "" : i.tag();
    }

    // ------------------------------------------------------------------ tag -> text component
    private record Seg(String text, TextColor color, Set<TextDecoration> decorations) {
        Component component() {
            Component c = Component.text(text);
            if (color != null) c = c.color(color);
            for (TextDecoration d : decorations) c = c.decoration(d, true);
            return c;
        }
    }

    private static TextColor colorOf(char code) {
        return switch (code) {
            case '0' -> NamedTextColor.BLACK;
            case '1' -> NamedTextColor.DARK_BLUE;
            case '2' -> NamedTextColor.DARK_GREEN;
            case '3' -> NamedTextColor.DARK_AQUA;
            case '4' -> NamedTextColor.DARK_RED;
            case '5' -> NamedTextColor.DARK_PURPLE;
            case '6' -> NamedTextColor.GOLD;
            case '7' -> NamedTextColor.GRAY;
            case '8' -> NamedTextColor.DARK_GRAY;
            case '9' -> NamedTextColor.BLUE;
            case 'a' -> NamedTextColor.GREEN;
            case 'b' -> NamedTextColor.AQUA;
            case 'c' -> NamedTextColor.RED;
            case 'd' -> NamedTextColor.LIGHT_PURPLE;
            case 'e' -> NamedTextColor.YELLOW;
            case 'f' -> NamedTextColor.WHITE;
            default -> null;
        };
    }

    private static TextDecoration decorationOf(char code) {
        return switch (code) {
            case 'k' -> TextDecoration.OBFUSCATED;
            case 'l' -> TextDecoration.BOLD;
            case 'm' -> TextDecoration.STRIKETHROUGH;
            case 'n' -> TextDecoration.UNDERLINED;
            case 'o' -> TextDecoration.ITALIC;
            default -> null;
        };
    }

    private static List<Seg> parse(String raw) {
        String s = Names.normalizeTag(raw);
        List<Seg> out = new ArrayList<>();
        TextColor color = null;
        Set<TextDecoration> decorations = EnumSet.noneOf(TextDecoration.class);
        StringBuilder buf = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                if (!buf.isEmpty()) {
                    out.add(new Seg(buf.toString(), color, EnumSet.copyOf(decorations.isEmpty() ? EnumSet.noneOf(TextDecoration.class) : decorations)));
                    buf.setLength(0);
                }
                char code = Character.toLowerCase(s.charAt(++i));
                if (code == 'r') {
                    color = null;
                    decorations.clear();
                } else if (decorationOf(code) != null) {
                    decorations.add(decorationOf(code)); // stays on, even if a colour code follows
                } else if (colorOf(code) != null) {
                    color = colorOf(code);
                }
            } else {
                buf.append(c);
            }
        }
        if (!buf.isEmpty()) out.add(new Seg(buf.toString(), color, EnumSet.copyOf(decorations.isEmpty() ? EnumSet.noneOf(TextDecoration.class) : decorations)));
        return out;
    }

    /** "[TAG]" with the tag's colours and formats; the brackets take the style of the tag's first part. */
    static Component tagComponent(String raw) {
        List<Seg> segs = parse(raw);
        Seg first = segs.isEmpty() ? null : segs.get(0);
        TextColor color = first == null ? null : first.color();
        Set<TextDecoration> deco = first == null ? EnumSet.noneOf(TextDecoration.class) : first.decorations();
        Component out = new Seg("[", color, deco).component();
        for (Seg sg : segs) out = out.append(sg.component());
        return out.append(new Seg("]", color, deco).component());
    }

    // ------------------------------------------------------------------ player list
    void start() {
        clearNameplates(); // teams left in the scoreboard by older versions or by a crash
        if (!enabled()) return;
        // clan changes (join, leave, new tag) show up within 5 seconds
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAll, 20L, 100L);
    }

    void refreshAll() {
        if (!enabled()) return;
        for (Player p : Bukkit.getOnlinePlayers()) refresh(p);
    }

    /** Rank tag first, then the clan tag: [DONO][OTG]. Empty when the player has neither. */
    private Component prefixOf(Player p) {
        Component out = Component.empty();
        boolean any = false;
        Ranks.Rank rank = plugin.getConfig().getBoolean("ranks.show-tag", true) ? plugin.ranks().rankOf(p.getUniqueId()) : null;
        if (rank != null) {
            out = out.append(tagComponent(rank.tag()));
            any = true;
        }
        String tag = tagOf(p);
        if (!tag.isEmpty()) {
            out = out.append(tagComponent(tag));
            any = true;
        }
        return any ? out : null;
    }

    private void refresh(Player p) {
        Component prefix = prefixOf(p);
        updateNameplate(p, prefix);
        Component want = prefix == null ? null : prefix.append(Component.text(" " + p.getName()));
        Component have = p.playerListName();
        if (want == null) {
            if (have != null && !have.equals(Component.text(p.getName()))) p.playerListName(null);
        } else if (!want.equals(have)) {
            p.playerListName(want);
        }
    }

    // ------------------------------------------------------------------ tag above the head
    private static String teamName(Player p) {
        return Names.teamName(p.getUniqueId());
    }

    /** The name over the head shows the scoreboard team prefix, for Java and Bedrock (Geyser). */
    private void updateNameplate(Player p, Component prefix) {
        if (!plugin.getConfig().getBoolean("tags.nameplate", true)) prefix = null;
        var board = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = board.getTeam(teamName(p));
        if (prefix == null) {
            if (team != null) team.unregister();
            return;
        }
        if (team == null) team = board.registerNewTeam(teamName(p));
        Component full = prefix.append(Component.text(" "));
        if (!full.equals(team.prefix())) team.prefix(full);
        if (!team.hasEntry(p.getName())) team.addEntry(p.getName());
    }

    void clearNameplates() {
        var board = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team t : List.copyOf(board.getTeams())) {
            if (Names.isOwnTeam(t.getName())) t.unregister();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Team t = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(teamName(e.getPlayer()));
        if (t != null) t.unregister();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (enabled()) Bukkit.getScheduler().runTask(plugin, () -> refresh(e.getPlayer()));
    }

    // ------------------------------------------------------------------ chat
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!enabled()) return;
        Component prefix = prefixOf(e.getPlayer());
        if (prefix == null) return;
        ChatRenderer previous = e.renderer();
        // The tag goes in front of the whole line, outside the < > of the name: [OTG]<+Nome> mensagem
        e.renderer((source, name, message, viewer) -> prefix.append(previous.render(source, name, message, viewer)));
    }
}
