package br.asthen.essentials.bukkit;

import br.asthen.essentials.core.Powers;
import br.asthen.essentials.core.Ranks;
import br.asthen.essentials.core.Ranks.Rank;
import br.asthen.essentials.core.Ranks.Result;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Owners and ranks. Only owners (and the console) can use /dono; it has no permission node that a permission
 * plugin or op could hand out. A rank is a tag plus powers: server permissions, the game modes the player may
 * switch to by command, flying, instant teleports and extra homes.
 */
final class RankService implements Listener {
    static final String OWNER_PERMISSION = "asthenessentials.owner";

    private final AsthenEssentials plugin;
    private final OwnerMenu menu;
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<>();
    private final Set<UUID> flyGranted = new HashSet<>();

    RankService(AsthenEssentials plugin) {
        this.plugin = plugin;
        this.menu = new OwnerMenu(plugin, this);
    }

    private Ranks ranks() {
        return plugin.ranks();
    }

    boolean isOwner(CommandSender s) {
        if (s instanceof ConsoleCommandSender) return true;
        return s instanceof Player p && ranks().isOwner(p.getUniqueId());
    }

    // ------------------------------------------------------------------ applying ranks to players
    void apply(Player p) {
        UUID id = p.getUniqueId();
        PermissionAttachment old = attachments.remove(id);
        if (old != null) {
            try {
                p.removeAttachment(old);
            } catch (IllegalArgumentException ignored) {
            }
        }
        Rank rank = ranks().rankOf(id);
        Set<Powers> powers = ranks().powersOf(id);
        boolean owner = ranks().isOwner(id);
        if (rank != null) {
            PermissionAttachment att = p.addAttachment(plugin);
            for (Powers power : powers) for (String node : power.nodes()) att.setPermission(node, true);
            if (!rank.gamemodes().isEmpty() || owner) att.setPermission("minecraft.command.gamemode", true);
            for (String node : rank.extraPerms()) att.setPermission(node, true);
            if (owner) att.setPermission(OWNER_PERMISSION, true);
            attachments.put(id, att);
        }
        boolean fly = powers.contains(Powers.FLY);
        if (fly) {
            flyGranted.add(id);
            p.setAllowFlight(true);
        } else if (flyGranted.remove(id) && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
        p.updateCommands();
    }

    void applyAll() {
        for (Player p : Bukkit.getOnlinePlayers()) apply(p);
    }

    boolean has(Player p, Powers power) {
        return ranks().has(p.getUniqueId(), power);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // first owners come from config.yml (owners: [Nick]) — the only way in without the console
        for (String n : plugin.getConfig().getStringList("owners")) {
            if (n.equalsIgnoreCase(p.getName()) && ranks().addOwner(p.getUniqueId()) == Result.OK) {
                plugin.getLogger().info(p.getName() + " virou dono (config.yml).");
            }
        }
        apply(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        attachments.remove(e.getPlayer().getUniqueId());
        flyGranted.remove(e.getPlayer().getUniqueId());
    }

    /** Players with the invulnerable power take no damage at all. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && has(p, Powers.INVULNERABLE)) e.setCancelled(true);
    }

    /** Ranks limit which game modes a player can pick with /gamemode (owners and players without a rank are not limited). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent e) {
        if (e.getCause() != PlayerGameModeChangeEvent.Cause.COMMAND) return;
        Set<String> allowed = ranks().allowedModes(e.getPlayer().getUniqueId());
        if (allowed == null) return;
        if (!allowed.contains(e.getNewGameMode().name().toLowerCase(Locale.ROOT))) {
            e.setCancelled(true);
            Msg.err(e.getPlayer(), "Seu cargo não pode usar o modo " + OwnerMenu.modeName(e.getNewGameMode().name().toLowerCase(Locale.ROOT)) + ".");
        }
    }

    // ------------------------------------------------------------------ /dono
    private UUID resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online.getUniqueId();
        OfflinePlayer off = Bukkit.getOfflinePlayer(name);
        return off.hasPlayedBefore() ? off.getUniqueId() : null;
    }

    static String text(Result r) {
        return switch (r) {
            case OK -> "Feito.";
            case INVALID -> "Valor inválido (nome: letras minúsculas, números e _, 2 a 16; tag: até 6 letras, cores com & ou §).";
            case EXISTS -> "Já existe um cargo com esse nome.";
            case NOT_FOUND -> "Não encontrado.";
            case PROTECTED -> "O cargo DONO é protegido (só a tag pode mudar).";
            case LAST_OWNER -> "Não dá para remover o último dono.";
            case ALREADY -> "Já está assim.";
        };
    }

    private void report(CommandSender s, Result r, String okMsg) {
        if (r == Result.OK) {
            Msg.ok(s, okMsg);
            applyAll();
        } else {
            Msg.err(s, text(r));
        }
    }

    boolean command(CommandSender s, String[] a) {
        if (!isOwner(s)) {
            Msg.err(s, "Só os donos do servidor podem usar isso.");
            return true;
        }
        if (a.length == 0) {
            if (s instanceof Player p) menu.open(p);
            else help(s);
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "add", "dono" -> {
                if (a.length < 2) return usage(s, "/dono add <jogador>");
                UUID id = resolve(a[1]);
                if (id == null) Msg.err(s, "Jogador não encontrado (ele precisa ter entrado no servidor).");
                else report(s, ranks().addOwner(id), a[1] + " agora é dono.");
            }
            case "remover" -> {
                if (a.length < 2) return usage(s, "/dono remover <jogador>");
                UUID id = resolve(a[1]);
                if (id == null) Msg.err(s, "Jogador não encontrado.");
                else report(s, ranks().removeOwner(id), a[1] + " não é mais dono.");
            }
            case "donos" -> {
                List<String> names = new ArrayList<>();
                for (UUID u : ranks().owners()) names.add(OwnerMenu.nameOf(u));
                Msg.info(s, "Donos: " + String.join(", ", names));
            }
            case "cargos" -> {
                for (Rank r : ranks().list()) {
                    Msg.info(s, r.id() + " [" + br.asthen.essentials.core.Names.plainTag(br.asthen.essentials.core.Names.normalizeTag(r.tag()))
                            + "] prioridade " + r.priority() + ", " + ranks().holdersOf(r.id()).size() + " jogador(es)");
                }
            }
            case "criar" -> {
                if (a.length < 3) return usage(s, "/dono criar <cargo> <tag>   (ex: /dono criar staff &b&lSTAFF)");
                report(s, ranks().create(a[1], a[2]), "Cargo " + a[1].toLowerCase(Locale.ROOT) + " criado. Use /dono para configurar os poderes.");
            }
            case "apagar" -> {
                if (a.length < 2) return usage(s, "/dono apagar <cargo>");
                report(s, ranks().delete(a[1]), "Cargo apagado.");
            }
            case "tag" -> {
                if (a.length < 3) return usage(s, "/dono tag <cargo> <tag>");
                report(s, ranks().setTag(a[1], a[2]), "Tag mudada.");
            }
            case "dar" -> {
                if (a.length < 3) return usage(s, "/dono dar <jogador> <cargo>");
                UUID id = resolve(a[1]);
                if (id == null) Msg.err(s, "Jogador não encontrado.");
                else report(s, ranks().give(id, a[2]), a[1] + " recebeu o cargo " + a[2].toLowerCase(Locale.ROOT) + ".");
            }
            case "tirar" -> {
                if (a.length < 2) return usage(s, "/dono tirar <jogador>");
                UUID id = resolve(a[1]);
                if (id == null) Msg.err(s, "Jogador não encontrado.");
                else report(s, ranks().take(id), a[1] + " ficou sem cargo.");
            }
            case "poder" -> {
                if (a.length < 4) return usage(s, "/dono poder <cargo> <poder> <on|off>");
                Powers p = Powers.byId(a[2]);
                if (p == null) Msg.err(s, "Poder desconhecido. Poderes: " + powerIds());
                else report(s, ranks().setPower(a[1], p, on(a[3])), "Poder atualizado.");
            }
            case "modo" -> {
                if (a.length < 4) return usage(s, "/dono modo <cargo> <survival|creative|adventure|spectator> <on|off>");
                report(s, ranks().setMode(a[1], a[2], on(a[3])), "Modo de jogo atualizado.");
            }
            case "homes" -> {
                if (a.length < 3) return usage(s, "/dono homes <cargo> <quantidade extra>");
                try {
                    report(s, ranks().setExtraHomes(a[1], Integer.parseInt(a[2])), "Homes extras atualizadas.");
                } catch (NumberFormatException e) {
                    Msg.err(s, "Use um número.");
                }
            }
            case "permissao" -> {
                if (a.length < 4) return usage(s, "/dono permissao <cargo> <add|remover> <permissão>");
                Result r = a[2].equalsIgnoreCase("remover") ? ranks().removePerm(a[1], a[3]) : ranks().addPerm(a[1], a[3]);
                report(s, r, "Permissões atualizadas.");
            }
            default -> help(s);
        }
        return true;
    }

    private static boolean on(String s) {
        return s.equalsIgnoreCase("on") || s.equalsIgnoreCase("sim") || s.equalsIgnoreCase("true");
    }

    private static String powerIds() {
        List<String> ids = new ArrayList<>();
        for (Powers p : Powers.values()) ids.add(p.id());
        return String.join(", ", ids);
    }

    private boolean usage(CommandSender s, String text) {
        Msg.err(s, "Use: " + text);
        return true;
    }

    private void help(CommandSender s) {
        Msg.info(s, "/dono (abre o menu) | add/remover <jogador> | donos | cargos | criar <cargo> <tag> | apagar <cargo> | tag <cargo> <tag>"
                + " | dar <jogador> <cargo> | tirar <jogador> | poder <cargo> <poder> <on|off> | modo <cargo> <modo> <on|off>"
                + " | homes <cargo> <n> | permissao <cargo> <add|remover> <permissão>");
    }

    List<String> tab(CommandSender s, String[] a) {
        List<String> out = new ArrayList<>();
        if (!isOwner(s)) return out;
        String cur = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        if (a.length == 1) {
            out.addAll(List.of("add", "remover", "donos", "cargos", "criar", "apagar", "tag", "dar", "tirar", "poder", "modo", "homes", "permissao"));
        } else {
            String sub = a[0].toLowerCase(Locale.ROOT);
            boolean player = (a.length == 2 && List.of("add", "dono", "remover", "dar", "tirar").contains(sub));
            boolean rank = (a.length == 2 && List.of("apagar", "tag", "poder", "modo", "homes", "permissao").contains(sub))
                    || (a.length == 3 && sub.equals("dar"));
            if (player) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            if (rank) for (Rank r : ranks().list()) out.add(r.id());
            if (a.length == 3 && sub.equals("poder")) for (Powers p : Powers.values()) out.add(p.id());
            if (a.length == 3 && sub.equals("modo")) out.addAll(Ranks.MODES);
            if (a.length == 4 && (sub.equals("poder") || sub.equals("modo"))) out.addAll(List.of("on", "off"));
            if (a.length == 3 && sub.equals("permissao")) out.addAll(List.of("add", "remover"));
        }
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(cur));
        return out;
    }
}
