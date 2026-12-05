package br.asthen.essentials.bukkit;

import br.asthen.essentials.core.Clans;
import br.asthen.essentials.core.Clans.Info;
import br.asthen.essentials.core.Loc;
import br.asthen.essentials.core.Punishments;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Clan commands and menus. The rules (one clan per player, one new clan per week) live in core.Clans. */
final class ClanService {
    private final AsthenEssentials plugin;

    ClanService(AsthenEssentials plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ config
    private Clans store() {
        return plugin.clans();
    }

    private int maxMembers() {
        return Math.max(2, plugin.getConfig().getInt("clan.max-members", 10));
    }

    private int maxWarps() {
        return Math.max(0, plugin.getConfig().getInt("clan.max-warps", 5));
    }

    private int createCooldownDays() {
        return Math.max(0, plugin.getConfig().getInt("clan.create-cooldown-days", 7));
    }

    private long createCooldownMs() {
        return createCooldownDays() * 86_400_000L;
    }

    /** true = one new clan per cooldown for the whole server; false = one per player. */
    private boolean globalLimit() {
        return !"player".equalsIgnoreCase(plugin.getConfig().getString("clan.create-limit", "global"));
    }

    private int maxVices() {
        return Math.max(0, plugin.getConfig().getInt("clan.max-vice-leaders", 2));
    }

    private int renameCooldownDays() {
        return Math.max(0, plugin.getConfig().getInt("clan.rename-cooldown-days", 7));
    }

    private long renameCooldownMs() {
        return renameCooldownDays() * 86_400_000L;
    }

    private boolean isAdmin(Player p) {
        return p.hasPermission(AdminItem.PERMISSION);
    }

    private static String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? "?" : n;
    }

    String text(Clans.Result r) {
        return switch (r) {
            case OK -> "Feito.";
            case INVALID_NAME -> "Nome inválido: use letras, números, _ ou - (até 25, sem espaços).";
            case INVALID_TAG -> "Tag inválida: até 6 letras/números; cor opcional com § ou & (ex.: §6§lOTG).";
            case NAME_TAKEN -> "Já existe um clã com esse nome.";
            case TAG_TAKEN -> "Essa tag já está em uso.";
            case ALREADY_IN_CLAN -> "Você já faz parte de um clã.";
            case WEEK_LIMIT -> globalLimit() ? "Só é possível criar 1 clã a cada " + createCooldownDays() + " dias no servidor."
                    : "Você só pode abrir 1 clã a cada " + createCooldownDays() + " dias.";
            case NOT_IN_CLAN -> "Você não faz parte de nenhum clã.";
            case NOT_LEADER -> "Só o líder do clã pode fazer isso.";
            case NOT_FOUND -> "Esse clã não existe.";
            case FULL -> "O clã já está no limite de " + maxMembers() + " membros.";
            case TARGET_IN_CLAN -> "Esse jogador já está em um clã.";
            case TARGET_NOT_MEMBER -> "Esse jogador não é do seu clã.";
            case NO_INVITE -> "Você não tem convite desse clã.";
            case NO_REQUEST -> "Esse pedido não existe mais.";
            case ALREADY_PENDING -> "Já existe um convite ou pedido pendente.";
            case SELF -> "Você não pode fazer isso consigo mesmo.";
            case LEADER_CANNOT_LEAVE -> "O líder não pode sair. Use /clan deletar.";
            case WARP_LIMIT -> "Seu clã já tem " + maxWarps() + " warps.";
            case INVALID_WARP -> "Nome de warp inválido: letras, números, _ ou - (até 24).";
            case WARP_NOT_FOUND -> "Essa warp não existe.";
            case NO_PERMISSION -> "Só o líder ou um vice-líder pode fazer isso.";
            case VICE_LIMIT -> maxVices() == 0 ? "O cargo de vice-líder está desativado."
                    : "O clã já tem " + maxVices() + " vice-líder(es).";
            case ALREADY_VICE -> "Esse membro já é vice-líder.";
            case NOT_VICE -> "Esse membro não é vice-líder.";
            case TARGET_IS_LEADER -> "Não dá para fazer isso com o líder.";
            case RENAME_COOLDOWN -> "O clã só pode ser renomeado a cada " + renameCooldownDays() + " dias.";
            case CLAN_BANNED -> "Banido do sistema de clãs.";
            case ALREADY_BANNED -> "Esse jogador já está banido dos clãs.";
            case NOT_BANNED -> "Esse jogador não está banido dos clãs.";
        };
    }

    /** Tells the player the result; returns true on OK. */
    private boolean report(Player p, Clans.Result r, String okMessage) {
        if (r == Clans.Result.OK) {
            Msg.ok(p, okMessage);
            return true;
        }
        if (r == Clans.Result.WEEK_LIMIT) {
            long left = store().millisUntilCanCreate(p.getUniqueId(), createCooldownMs(), globalLimit());
            Msg.err(p, text(r) + " Falta " + Punishments.formatDuration(left) + ".");
        } else if (r == Clans.Result.RENAME_COOLDOWN) {
            long left = store().millisUntilCanRename(p.getUniqueId(), renameCooldownMs());
            Msg.err(p, text(r) + " Falta " + Punishments.formatDuration(left) + ".");
        } else {
            Msg.err(p, text(r));
        }
        return false;
    }

    private void tell(UUID id, String message) {
        Player p = Bukkit.getPlayer(id);
        if (p != null) Msg.info(p, message);
    }

    // ------------------------------------------------------------------ actions
    void create(Player p, String name, String tag, String bio) {
        if (report(p, store().create(p.getUniqueId(), name, tag, bio, createCooldownMs(), globalLimit(), isAdmin(p)), "Clã " + name + " criado!")) {
            openMenu(p);
        }
    }

    void invite(Player p, String targetName) {
        Player t = Bukkit.getPlayerExact(targetName);
        if (t == null) {
            Msg.err(p, "Jogador não está online.");
            return;
        }
        String clan = store().clanOf(p.getUniqueId());
        if (!report(p, store().invite(p.getUniqueId(), t.getUniqueId(), maxMembers()), "Convite enviado para " + t.getName() + ".")) {
            return;
        }
        Msg.info(t, p.getName() + " convidou você para o clã " + clan + ". Use /clan aceitar " + clan + " ou /clan recusar " + clan + ".");
        if (plugin.inAllowedWorld(t)) openInvite(t, clan);
    }

    void accept(Player p, String clan) {
        String real = realName(clan);
        Info leaderOf = store().info(real);
        if (report(p, store().accept(p.getUniqueId(), clan, maxMembers()), "Você entrou no clã " + real + "!") && leaderOf != null) {
            tell(leaderOf.leader(), p.getName() + " entrou no seu clã.");
        }
    }

    void decline(Player p, String clan) {
        report(p, store().decline(p.getUniqueId(), clan), "Convite recusado.");
    }

    void request(Player p, String clan) {
        String real = realName(clan);
        Info info = store().info(real);
        if (report(p, store().request(p.getUniqueId(), clan, maxMembers()), "Pedido enviado ao clã " + real + ". Aguarde o líder.") && info != null) {
            tell(info.leader(), p.getName() + " quer entrar no seu clã. Veja em /clan pedidos.");
            for (UUID v : info.vices()) tell(v, p.getName() + " quer entrar no clã. Veja em /clan pedidos.");
        }
    }

    void acceptRequest(Player p, UUID target) {
        if (report(p, store().acceptRequest(p.getUniqueId(), target, maxMembers()), nameOf(target) + " entrou no clã.")) {
            tell(target, "Seu pedido foi aceito! Você agora está no clã " + store().clanOf(target) + ".");
        }
    }

    void declineRequest(Player p, UUID target) {
        if (report(p, store().declineRequest(p.getUniqueId(), target), "Pedido recusado.")) {
            tell(target, "Seu pedido para entrar no clã foi recusado.");
        }
    }

    void leave(Player p) {
        String clan = store().clanOf(p.getUniqueId());
        Info info = store().infoOf(p.getUniqueId());
        if (report(p, store().leave(p.getUniqueId()), "Você saiu do clã " + clan + ".") && info != null) {
            tell(info.leader(), p.getName() + " saiu do clã.");
        }
    }

    void kick(Player p, UUID target) {
        if (report(p, store().kick(p.getUniqueId(), target), nameOf(target) + " foi expulso do clã.")) {
            tell(target, "Você foi expulso do clã.");
        }
    }

    void delete(Player p) {
        Info info = store().infoOf(p.getUniqueId());
        if (report(p, store().delete(p.getUniqueId()), "Clã deletado.") && info != null) {
            for (UUID id : info.members()) if (!id.equals(p.getUniqueId())) tell(id, "O clã " + info.name() + " foi deletado pelo líder.");
        }
    }

    void rename(Player p, String newName) {
        String old = store().clanOf(p.getUniqueId());
        long cooldown = isAdmin(p) ? 0 : renameCooldownMs(); // admins rename whenever they want
        if (report(p, store().rename(p.getUniqueId(), newName, cooldown), "Clã " + old + " agora se chama " + newName + ".")) {
            Info i = store().infoOf(p.getUniqueId());
            if (i != null) for (UUID id : i.members()) if (!id.equals(p.getUniqueId())) tell(id, "O clã " + old + " agora se chama " + newName + ".");
        }
    }

    void promote(Player p, UUID target) {
        if (report(p, store().promote(p.getUniqueId(), target, maxVices()), nameOf(target) + " agora é vice-líder.")) {
            tell(target, "Você foi promovido a vice-líder do clã " + store().clanOf(target) + ".");
        }
    }

    void demote(Player p, UUID target) {
        if (report(p, store().demote(p.getUniqueId(), target), nameOf(target) + " não é mais vice-líder.")) {
            tell(target, "Você deixou de ser vice-líder do clã.");
        }
    }

    void setWarp(Player p, String name) {
        if (!plugin.requireAllowedWorld(p)) return;
        Loc loc = Teleporter.toLoc(p.getLocation());
        report(p, store().setWarp(p.getUniqueId(), name, loc, maxWarps()), "Warp " + name + " salva.");
    }

    void delWarp(Player p, String name) {
        report(p, store().delWarp(p.getUniqueId(), name), "Warp " + name + " apagada.");
    }

    void warp(Player p, String name) {
        if (!plugin.requireAllowedWorld(p)) return;
        Loc loc = store().warp(p.getUniqueId(), name);
        if (loc == null) {
            Msg.err(p, store().clanOf(p.getUniqueId()) == null ? text(Clans.Result.NOT_IN_CLAN) : text(Clans.Result.WARP_NOT_FOUND));
            return;
        }
        plugin.teleporter().go(p, Teleporter.toLocation(loc), "a warp " + name);
    }

    private String realName(String clan) {
        Info i = store().info(clan);
        return i == null ? clan : i.name();
    }

    private void sendInfo(Player p, Info i) {
        Msg.info(p, "Clã " + i.name() + (i.tag().isEmpty() ? "" : " [" + br.asthen.essentials.core.Names.plainTag(i.tag()) + "]"));
        if (!i.bio().isEmpty()) Msg.info(p, i.bio());
        Msg.info(p, "Líder: " + nameOf(i.leader()) + " | Membros: " + i.members().size() + "/" + maxMembers());
        if (!i.vices().isEmpty()) {
            List<String> vs = new ArrayList<>();
            for (UUID id : i.vices()) vs.add(nameOf(id));
            Msg.info(p, "Vice-líderes: " + String.join(", ", vs));
        }
        List<String> names = new ArrayList<>();
        for (UUID id : i.members()) names.add(nameOf(id));
        Msg.info(p, "Integrantes: " + String.join(", ", names));
        if (i.createdAt() > 0) {
            Msg.info(p, "Criado há " + Punishments.formatDuration(System.currentTimeMillis() - i.createdAt()));
        }
    }

    // ------------------------------------------------------------------ command
    boolean command(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            Msg.err(s, "Só jogadores podem usar este comando.");
            return true;
        }
        if (a.length == 0) {
            openMenu(p);
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        String arg = a.length > 1 ? a[1] : "";
        String rest = a.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length)) : "";
        switch (sub) {
            case "criar" -> {
                if (arg.isEmpty()) Msg.err(p, "Uso: /clan criar <nome> [tag]");
                else create(p, arg, a.length > 2 ? a[2] : "", "");
            }
            case "convidar" -> {
                if (arg.isEmpty()) Msg.err(p, "Uso: /clan convidar <jogador>");
                else invite(p, arg);
            }
            case "aceitar" -> usage(p, arg, "/clan aceitar <clã>", () -> accept(p, arg));
            case "recusar" -> usage(p, arg, "/clan recusar <clã>", () -> decline(p, arg));
            case "pedir" -> usage(p, arg, "/clan pedir <clã>", () -> request(p, arg));
            case "pedidos" -> openRequests(p);
            case "aceitarpedido" -> withTarget(p, arg, "/clan aceitarpedido <jogador>", id -> acceptRequest(p, id));
            case "recusarpedido" -> withTarget(p, arg, "/clan recusarpedido <jogador>", id -> declineRequest(p, id));
            case "expulsar" -> withTarget(p, arg, "/clan expulsar <jogador>", id -> kick(p, id));
            case "sair" -> leave(p);
            case "deletar" -> delete(p);
            case "vice" -> withTarget(p, arg, "/clan vice <jogador>", id -> promote(p, id));
            case "desvice" -> withTarget(p, arg, "/clan desvice <jogador>", id -> demote(p, id));
            case "renomear" -> usage(p, arg, "/clan renomear <novo nome>", () -> rename(p, arg));
            case "tag" -> report(p, store().setTag(p.getUniqueId(), arg), "Tag atualizada.");
            case "bio" -> report(p, store().setBio(p.getUniqueId(), rest), "Bio atualizada.");
            case "setwarp" -> usage(p, arg, "/clan setwarp <nome>", () -> setWarp(p, arg));
            case "delwarp" -> usage(p, arg, "/clan delwarp <nome>", () -> delWarp(p, arg));
            case "warp" -> usage(p, arg, "/clan warp <nome>", () -> warp(p, arg));
            case "lista" -> openList(p);
            case "info" -> {
                Info i = arg.isEmpty() ? store().infoOf(p.getUniqueId()) : store().info(arg);
                if (i == null) Msg.err(p, arg.isEmpty() ? text(Clans.Result.NOT_IN_CLAN) : text(Clans.Result.NOT_FOUND));
                else sendInfo(p, i);
            }
            default -> Msg.err(p, "Uso: /clan [criar|convidar|aceitar|recusar|pedir|pedidos|expulsar|vice|desvice|renomear|sair|deletar|tag|bio|setwarp|delwarp|warp|lista|info]");
        }
        return true;
    }

    private void usage(Player p, String arg, String usage, Runnable run) {
        if (arg.isEmpty()) Msg.err(p, "Uso: " + usage);
        else run.run();
    }

    /** Resolves a name among the clan's members and pending requesters (offline players included). */
    private void withTarget(Player p, String name, String usage, java.util.function.Consumer<UUID> run) {
        if (name.isEmpty()) {
            Msg.err(p, "Uso: " + usage);
            return;
        }
        Info mine = store().infoOf(p.getUniqueId());
        List<UUID> pool = new ArrayList<>(store().requestsOf(p.getUniqueId()));
        if (mine != null) pool.addAll(mine.members());
        for (UUID id : pool) {
            if (nameOf(id).equalsIgnoreCase(name)) {
                run.accept(id);
                return;
            }
        }
        Msg.err(p, "Não encontrei " + name + " entre os membros ou pedidos do seu clã.");
    }

    List<String> tab(CommandSender s, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            out.addAll(List.of("criar", "convidar", "aceitar", "recusar", "pedir", "pedidos", "aceitarpedido", "recusarpedido",
                    "expulsar", "vice", "desvice", "renomear", "sair", "deletar", "tag", "bio", "setwarp", "delwarp", "warp", "lista", "info"));
        } else if (a.length == 2 && s instanceof Player p) {
            switch (a[0].toLowerCase(Locale.ROOT)) {
                case "convidar" -> Bukkit.getOnlinePlayers().forEach(o -> out.add(o.getName()));
                case "aceitar", "recusar" -> out.addAll(store().invitesFor(p.getUniqueId()));
                case "pedir", "info" -> out.addAll(store().names());
                case "warp", "delwarp" -> out.addAll(store().warpNames(p.getUniqueId()));
                case "aceitarpedido", "recusarpedido" -> store().requestsOf(p.getUniqueId()).forEach(id -> out.add(nameOf(id)));
                case "expulsar", "vice", "desvice" -> {
                    Info i = store().infoOf(p.getUniqueId());
                    if (i != null) i.members().forEach(id -> out.add(nameOf(id)));
                }
                default -> {
                }
            }
        }
        String cur = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(cur));
        return out;
    }

    // ------------------------------------------------------------------ menus
    private Menu.Entry back(String label, Runnable to) {
        return new Menu.Entry("Voltar", Material.ARROW, label, to);
    }

    private void open(Player p, String title, String content, List<Menu.Entry> e) {
        plugin.menus().open(p, new Menu(title, content, e));
    }

    private void confirm(Player p, String title, String question, Runnable yes, Runnable no) {
        List<Menu.Entry> e = new ArrayList<>();
        e.add(new Menu.Entry("Confirmar", Material.LIME_CONCRETE, question, yes));
        e.add(new Menu.Entry("Cancelar", Material.RED_CONCRETE, "Voltar sem fazer nada.", no));
        open(p, title, question, e);
    }

    void openMenu(Player p) {
        if (!plugin.requireAllowedWorld(p)) return;
        UUID me = p.getUniqueId();
        Info mine = store().infoOf(me);
        List<Menu.Entry> e = new ArrayList<>();
        String content;
        if (mine == null) {
            content = "Você não está em nenhum clã.";
            e.add(new Menu.Entry("Criar clã", Material.WHITE_BANNER, "Abra o seu clã (1 por semana).", () -> askCreate(p)));
            e.add(new Menu.Entry("Lista de clãs", Material.BOOK, "Veja os clãs e peça para entrar.", () -> openList(p)));
            List<String> invites = store().invitesFor(me);
            if (!invites.isEmpty()) {
                e.add(new Menu.Entry("Convites (" + invites.size() + ")", Material.PAPER, "Convites recebidos.", () -> openInvites(p)));
            }
        } else {
            Clans.Role role = store().roleOf(me);
            boolean leader = role == Clans.Role.LEADER;
            boolean manager = leader || role == Clans.Role.VICE;
            content = "Clã " + mine.name() + " | " + mine.members().size() + "/" + maxMembers() + " membros"
                    + (role == Clans.Role.VICE ? " | você é vice-líder" : "");
            e.add(new Menu.Entry("Informações", Material.BOOK, "Dados do seu clã.", () -> {
                sendInfo(p, mine);
                openMenu(p);
            }));
            e.add(new Menu.Entry("Membros", Material.PLAYER_HEAD, manager ? "Veja e gerencie os membros." : "Quem está no clã.", () -> openMembers(p)));
            e.add(new Menu.Entry("Warps do clã", Material.ENDER_PEARL, "Teleporte para as warps do clã.", () -> openWarps(p)));
            if (manager) {
                e.add(new Menu.Entry("Convidar jogador", Material.NAME_TAG, "Convide alguém que esteja online.", () -> openInvitePicker(p)));
                int n = store().requestsOf(me).size();
                e.add(new Menu.Entry("Pedidos de entrada (" + n + ")", Material.PAPER, "Aceite ou recuse pedidos.", () -> openRequests(p)));
            }
            if (leader) {
                e.add(new Menu.Entry("Renomear clã", Material.WRITABLE_BOOK, "Troque o nome (1 vez a cada " + renameCooldownDays() + " dias).", () -> askRename(p)));
                e.add(new Menu.Entry("Deletar clã", Material.TNT, "Apaga o clã para todos.",
                        () -> confirm(p, "Deletar clã", "Apagar o clã " + mine.name() + " para sempre?", () -> delete(p), () -> openMenu(p))));
            } else {
                e.add(new Menu.Entry("Sair do clã", Material.BARRIER, "Deixa o clã.",
                        () -> confirm(p, "Sair do clã", "Sair do clã " + mine.name() + "?", () -> leave(p), () -> openMenu(p))));
            }
        }
        e.add(back("Volta ao menu principal.", () -> plugin.menus().openMain(p)));
        open(p, "Clã", content, e);
    }

    private void askCreate(Player p) {
        long left = isAdmin(p) ? 0 : store().millisUntilCanCreate(p.getUniqueId(), createCooldownMs(), globalLimit());
        if (left > 0) {
            Msg.err(p, text(Clans.Result.WEEK_LIMIT) + " Falta " + Punishments.formatDuration(left) + ".");
            openMenu(p);
            return;
        }
        plugin.menus().ask(p, "Criar clã", "Nome do clã (letras, números, _ ou -):", "Nome", false,
                name -> plugin.menus().ask(p, "Criar clã", "Tag do clã (até 6 letras/números; cor com § ou &, ex.: §6§lOTG):", "Tag", true,
                        tag -> create(p, name, tag, ""), () -> openMenu(p)),
                () -> openMenu(p));
    }

    private void askRename(Player p) {
        plugin.menus().ask(p, "Renomear clã", "Novo nome do clã (letras, números, _ ou -):", "Novo nome", false,
                name -> {
                    rename(p, name);
                    openMenu(p);
                }, () -> openMenu(p));
    }

    private void openList(Player p) {
        List<Menu.Entry> e = new ArrayList<>();
        for (String n : store().names()) {
            Info i = store().info(n);
            if (i == null) continue;
            String tag = i.tag().isEmpty() ? "" : " [" + br.asthen.essentials.core.Names.plainTag(i.tag()) + "]";
            e.add(new Menu.Entry(i.name() + tag, Material.WHITE_BANNER, i.members().size() + " membros | líder " + nameOf(i.leader()),
                    () -> openClan(p, i.name())));
            if (e.size() >= 45) break;
        }
        e.add(back("Volta ao menu do clã.", () -> openMenu(p)));
        open(p, "Lista de clãs", e.size() == 1 ? "Ainda não há clãs." : "Escolha um clã.", e);
    }

    private void openClan(Player p, String name) {
        Info i = store().info(name);
        if (i == null) {
            openList(p);
            return;
        }
        sendInfo(p, i);
        List<Menu.Entry> e = new ArrayList<>();
        if (store().clanOf(p.getUniqueId()) == null) {
            e.add(new Menu.Entry("Pedir para entrar", Material.OAK_DOOR, "O líder decide se aceita.", () -> {
                request(p, i.name());
                openList(p);
            }));
        }
        e.add(back("Volta à lista.", () -> openList(p)));
        open(p, "Clã " + i.name(), i.bio().isEmpty() ? "Sem descrição." : i.bio(), e);
    }

    private void openInvites(Player p) {
        List<Menu.Entry> e = new ArrayList<>();
        for (String c : store().invitesFor(p.getUniqueId())) {
            e.add(new Menu.Entry(c, Material.PAPER, "Ver o convite.", () -> openInvite(p, c)));
            if (e.size() >= 45) break;
        }
        e.add(back("Volta ao menu do clã.", () -> openMenu(p)));
        open(p, "Convites", "Escolha um convite.", e);
    }

    private void openInvite(Player p, String clan) {
        List<Menu.Entry> e = new ArrayList<>();
        e.add(new Menu.Entry("Aceitar", Material.LIME_CONCRETE, "Entrar no clã " + clan + ".", () -> accept(p, clan)));
        e.add(new Menu.Entry("Recusar", Material.RED_CONCRETE, "Recusar o convite.", () -> decline(p, clan)));
        open(p, "Convite de clã", "Você foi convidado para o clã " + clan + ".", e);
    }

    private String roleLabel(Info i, UUID id) {
        if (id.equals(i.leader())) return "Líder";
        return i.vices().contains(id) ? "Vice-líder" : "Membro";
    }

    private void openMembers(Player p) {
        Info i = store().infoOf(p.getUniqueId());
        if (i == null) {
            openMenu(p);
            return;
        }
        UUID me = p.getUniqueId();
        boolean leader = i.leader().equals(me);
        boolean vice = i.vices().contains(me);
        List<Menu.Entry> e = new ArrayList<>();
        for (UUID id : i.members()) {
            String n = nameOf(id);
            boolean target = id.equals(i.leader());
            boolean targetVice = i.vices().contains(id);
            Runnable action;
            String hint = roleLabel(i, id);
            if (id.equals(me) || target) {
                action = () -> openMembers(p);
            } else if (leader) {
                action = () -> openMemberActions(p, id);
                hint += " | clique para gerenciar";
            } else if (vice && !targetVice) {
                action = () -> confirm(p, "Expulsar", "Expulsar " + n + " do clã?", () -> {
                    kick(p, id);
                    openMembers(p);
                }, () -> openMembers(p));
                hint += " | clique para expulsar";
            } else {
                action = () -> openMembers(p);
            }
            e.add(new Menu.Entry(n, Material.PLAYER_HEAD, hint, action));
            if (e.size() >= 45) break;
        }
        e.add(back("Volta ao menu do clã.", () -> openMenu(p)));
        open(p, "Membros", i.members().size() + "/" + maxMembers(), e);
    }

    /** Leader only: promote or demote a vice-leader, or remove the member. */
    private void openMemberActions(Player p, UUID id) {
        Info i = store().infoOf(p.getUniqueId());
        if (i == null || !i.leader().equals(p.getUniqueId()) || !i.members().contains(id)) {
            openMembers(p);
            return;
        }
        String n = nameOf(id);
        List<Menu.Entry> e = new ArrayList<>();
        if (i.vices().contains(id)) {
            e.add(new Menu.Entry("Tirar de vice-líder", Material.RED_DYE, n + " volta a ser membro comum.", () -> {
                demote(p, id);
                openMemberActions(p, id);
            }));
        } else if (maxVices() > 0) {
            e.add(new Menu.Entry("Promover a vice-líder", Material.GOLD_INGOT,
                    "Pode convidar, aceitar pedidos e expulsar membros (" + i.vices().size() + "/" + maxVices() + ").", () -> {
                        promote(p, id);
                        openMemberActions(p, id);
                    }));
        }
        e.add(new Menu.Entry("Expulsar do clã", Material.LEATHER_BOOTS, "Remove " + n + " do clã.",
                () -> confirm(p, "Expulsar", "Expulsar " + n + " do clã?", () -> {
                    kick(p, id);
                    openMembers(p);
                }, () -> openMemberActions(p, id))));
        e.add(back("Volta aos membros.", () -> openMembers(p)));
        open(p, n, roleLabel(i, id), e);
    }

    private void openRequests(Player p) {
        List<Menu.Entry> e = new ArrayList<>();
        for (UUID id : store().requestsOf(p.getUniqueId())) {
            String n = nameOf(id);
            e.add(new Menu.Entry(n, Material.PLAYER_HEAD, "Clique para decidir.", () -> {
                List<Menu.Entry> d = new ArrayList<>();
                d.add(new Menu.Entry("Aceitar", Material.LIME_CONCRETE, n + " entra no clã.", () -> {
                    acceptRequest(p, id);
                    openRequests(p);
                }));
                d.add(new Menu.Entry("Recusar", Material.RED_CONCRETE, "Recusa o pedido.", () -> {
                    declineRequest(p, id);
                    openRequests(p);
                }));
                open(p, "Pedido de " + n, n + " quer entrar no clã.", d);
            }));
            if (e.size() >= 45) break;
        }
        e.add(back("Volta ao menu do clã.", () -> openMenu(p)));
        open(p, "Pedidos de entrada", e.size() == 1 ? "Nenhum pedido pendente." : "Quem quer entrar?", e);
    }

    private void openInvitePicker(Player p) {
        List<Menu.Entry> e = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p) || store().clanOf(o.getUniqueId()) != null) continue;
            String n = o.getName();
            e.add(new Menu.Entry(n, Material.PLAYER_HEAD, "Convidar " + n + ".", () -> {
                invite(p, n);
                openMenu(p);
            }));
            if (e.size() >= 45) break;
        }
        e.add(back("Volta ao menu do clã.", () -> openMenu(p)));
        open(p, "Convidar jogador", e.size() == 1 ? "Ninguém disponível online." : "Quem convidar?", e);
    }

    private void openWarps(Player p) {
        Info i = store().infoOf(p.getUniqueId());
        if (i == null) {
            openMenu(p);
            return;
        }
        boolean leader = i.leader().equals(p.getUniqueId());
        List<Menu.Entry> e = new ArrayList<>();
        for (String w : i.warps()) {
            e.add(new Menu.Entry(w, Material.ENDER_PEARL, "Ir para a warp (fique parado).", () -> warp(p, w)));
            if (e.size() >= 40) break;
        }
        if (leader) {
            e.add(new Menu.Entry("Criar warp aqui", Material.LIME_DYE, "Salva sua posição atual.",
                    () -> plugin.menus().ask(p, "Criar warp", "Nome da warp:", "Nome", false, n -> {
                        setWarp(p, n);
                        openWarps(p);
                    }, () -> openWarps(p))));
            for (String w : i.warps()) {
                e.add(new Menu.Entry("Apagar " + w, Material.BARRIER, "Remove a warp " + w + ".", () -> {
                    delWarp(p, w);
                    openWarps(p);
                }));
                if (e.size() >= 53) break;
            }
        }
        e.add(back("Volta ao menu do clã.", () -> openMenu(p)));
        open(p, "Warps do clã", i.warps().isEmpty() ? "O clã ainda não tem warps." : "Escolha uma warp.", e);
    }
}
