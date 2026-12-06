package br.asthen.essentials.bukkit;

import br.asthen.essentials.core.Powers;
import br.asthen.essentials.core.Punishments;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Admin panel: pick a player, then read their inventory / ender chest, kick, mute or ban (with a time).
 * Kick, ban and mute go through the plugin's own commands, so the rules and the log stay in one place.
 */
final class AdminMenu {
    /** Prefixed so a vanilla /ban or /kick can never be picked instead of ours. */
    private static final String PREFIX = "asthenessentials:";

    private record Duration(String label, String token, Material icon) {
    }

    private static final List<Duration> DURATIONS = List.of(
            new Duration("30 minutos", "30m", Material.CLOCK),
            new Duration("2 horas", "2h", Material.CLOCK),
            new Duration("1 dia", "1d", Material.CLOCK),
            new Duration("7 dias", "7d", Material.CLOCK),
            new Duration("30 dias", "30d", Material.CLOCK),
            new Duration("Permanente", "", Material.BEDROCK));

    private final AsthenEssentials plugin;

    private final AdminClans clans;
    private final AdminHomes homes;

    AdminMenu(AsthenEssentials plugin) {
        this.plugin = plugin;
        this.clans = new AdminClans(plugin, this);
        this.homes = new AdminHomes(plugin);
    }

    private boolean allowed(Player p) {
        if (p.hasPermission(AdminItem.PERMISSION)) return true;
        Msg.err(p, "Sem permissão.");
        return false;
    }

    private void run(Player p, String command) {
        p.performCommand(PREFIX + command);
    }

    private Menu.Entry back(String label, Runnable to) {
        return new Menu.Entry("Voltar", Material.ARROW, label, to);
    }

    /** The target, or null (after telling the admin and going back to the player list). */
    private Player online(Player admin, UUID id) {
        Player t = Bukkit.getPlayer(id);
        if (t == null) {
            Msg.err(admin, "Esse jogador saiu do servidor.");
            openPlayers(admin);
        }
        return t;
    }

    // ------------------------------------------------------------------ main
    void openMain(Player p) {
        if (!allowed(p)) return;
        List<Menu.Entry> e = new ArrayList<>();
        e.add(new Menu.Entry("Jogadores online", Material.PLAYER_HEAD,
                "Ir até o jogador, ver inventário e baú do ender,\nexpulsar, silenciar ou banir.", () -> openPlayers(p)));
        java.util.List<String> modes = plugin.rankService().modesFor(p);
        if (plugin.rankService().canSwitchMode(p) && modes.size() > 1) {
            e.add(new Menu.Entry("Trocar modo de jogo", Material.ENDER_EYE, "Agora: " + OwnerMenu.modeName(p.getGameMode().name().toLowerCase(java.util.Locale.ROOT))
                    + ".\nClique para trocar (sobrevivência/espectador).\nTambém: agachado + botão direito com a vara, ou /modo.", () -> {
                plugin.rankService().switchMode(p);
                openMain(p);
            }));
        }
        if (backpackPlugin() != null && !plugin.rankService().has(p, Powers.NO_ITEMS)) {
            e.add(new Menu.Entry("Mochilas", Material.PURPLE_SHULKER_BOX,
                    "Ver a mochila de qualquer jogador que tenha uma.", () -> openBackpacks(p)));
        }
        e.add(new Menu.Entry("Clãs", Material.WHITE_BANNER,
                "Gerenciar clãs: membros, líder, vice, warps, renomear, deletar e banir dos clãs.", () -> clans.openList(p)));
        e.add(new Menu.Entry("Homes dos jogadores", Material.RED_BED,
                "Ver as homes de qualquer jogador, ir até elas ou apagar.", () -> homes.openOwners(p, () -> openMain(p))));
        e.add(new Menu.Entry("Denúncias", Material.BOOK, "Ver quem foi denunciado, por quem e o motivo.", () -> openReports(p)));
        e.add(new Menu.Entry("Banidos", Material.BARRIER, "Ver e remover banimentos.", () -> openPunished(p, Punishments.Kind.BAN)));
        e.add(new Menu.Entry("Silenciados", Material.BELL, "Ver e remover silenciamentos.", () -> openPunished(p, Punishments.Kind.MUTE)));
        plugin.menus().open(p, new Menu("Painel Admin", "Escolha uma opção:", e));
    }

    // ------------------------------------------------------------------ players
    /** The AsthenBackpack plugin when it is loaded, else null. Used through reflection, so it is optional. */
    private org.bukkit.plugin.Plugin backpackPlugin() {
        org.bukkit.plugin.Plugin bp = Bukkit.getPluginManager().getPlugin("AsthenBackpack");
        return bp != null && bp.isEnabled() ? bp : null;
    }

    /** Lists every account that has a Mochila, from the AsthenBackpack plugin. */
    @SuppressWarnings("unchecked")
    private void openBackpacks(Player p) {
        org.bukkit.plugin.Plugin bp = backpackPlugin();
        if (bp == null) {
            Msg.err(p, "O AsthenBackpack não está carregado.");
            return;
        }
        java.util.List<java.util.UUID> owners;
        try {
            owners = (java.util.List<java.util.UUID>) bp.getClass().getMethod("owners").invoke(bp);
        } catch (ReflectiveOperationException ex) {
            Msg.err(p, "Não consegui ler as mochilas. Veja o console.");
            plugin.getLogger().warning("AsthenBackpack sem o método owners(): " + ex);
            return;
        }
        java.util.List<Menu.Entry> e = new java.util.ArrayList<>();
        for (java.util.UUID id : owners) {
            org.bukkit.OfflinePlayer off = Bukkit.getOfflinePlayer(id);
            String name = off.getName() != null ? off.getName() : id.toString();
            e.add(new Menu.Entry(name, Material.PLAYER_HEAD, "Clique para ver e pegar itens da mochila.",
                    () -> openOwnerBackpack(p, id)));
        }
        if (e.isEmpty()) e.add(new Menu.Entry("Ninguém tem mochila ainda", Material.BARRIER, "", () -> {}));
        e.add(back("Volta ao painel.", () -> openMain(p)));
        plugin.menus().open(p, new Menu("Mochilas (" + owners.size() + ")", "Escolha uma mochila:", e));
    }

    /** Opens the live backpack of the account (the same one its owner uses) to this admin. */
    @SuppressWarnings("unchecked")
    private void openOwnerBackpack(Player p, java.util.UUID id) {
        if (plugin.rankService().has(p, Powers.NO_ITEMS)) {
            Msg.err(p, "Seu cargo não pode abrir mochilas.");
            return;
        }
        org.bukkit.plugin.Plugin bp = backpackPlugin();
        if (bp == null) return;
        try {
            org.bukkit.inventory.Inventory inv = (org.bukkit.inventory.Inventory)
                    bp.getClass().getMethod("liveInventory", java.util.UUID.class).invoke(bp, id);
            if (inv == null) {
                Msg.err(p, "Essa conta não tem mochila.");
                return;
            }
            plugin.getLogger().info(p.getName() + " abriu a mochila de " + id);
            p.openInventory(inv);
        } catch (ReflectiveOperationException ex) {
            Msg.err(p, "Não consegui abrir a mochila. Veja o console.");
            plugin.getLogger().warning("AsthenBackpack sem o método liveInventory(): " + ex);
        }
    }

    void openPlayers(Player p) {
        if (!allowed(p)) return;
        List<Menu.Entry> e = new ArrayList<>();
        for (Player other : Bukkit.getOnlinePlayers()) {
            UUID id = other.getUniqueId();
            e.add(new Menu.Entry(other.getName(), Material.PLAYER_HEAD, "Clique para gerenciar.", () -> openPlayer(p, id)));
            if (e.size() >= 44) break;
        }
        e.add(back("Volta ao painel.", () -> openMain(p)));
        plugin.menus().open(p, new Menu("Jogadores online", "Escolha um jogador:", e));
    }

    void openPlayer(Player p, UUID id) {
        if (!allowed(p)) return;
        Player t = online(p, id);
        if (t == null) return;
        String name = t.getName();
        List<Menu.Entry> e = new ArrayList<>();
        boolean lookOnly = plugin.rankService().has(p, Powers.NO_ITEMS);
        if (!t.equals(p)) {
            e.add(new Menu.Entry("Teleportar até " + name, Material.ENDER_PEARL, "Vai agora, sem espera.", () -> goTo(p, id)));
        }
        e.add(new Menu.Entry("Ver inventário", Material.CHEST, lookOnly ? "Só olhar (seu cargo não pega itens)."
                : "Clique em um item para pegá-lo\n(armadura, espada, o que for).", () -> viewInventory(p, id)));
        e.add(new Menu.Entry("Ver baú do ender", Material.ENDER_CHEST, lookOnly ? "Só olhar (seu cargo não pega itens)."
                : "Clique em um item para pegá-lo.", () -> viewEnder(p, id)));
        if (!t.equals(p)) { // never punish yourself by accident
            if (plugin.punishments().active(Punishments.Kind.MUTE, id) != null) {
                e.add(new Menu.Entry("Remover silêncio", Material.BELL, name + " já está silenciado.\nClique para liberar o chat.", () -> {
                    run(p, "unmute " + name);
                    openPlayer(p, id);
                }));
            } else {
                e.add(new Menu.Entry("Silenciar", Material.PAPER, "Escolher o tempo e o motivo.", () -> openDuration(p, Punishments.Kind.MUTE, id)));
            }
            e.add(new Menu.Entry("Expulsar", Material.LEATHER_BOOTS, "Tira " + name + " do servidor agora\n(ele pode voltar).", () -> askKick(p, id)));
            e.add(new Menu.Entry("Banir", Material.TNT, "Escolher o tempo e o motivo.", () -> openDuration(p, Punishments.Kind.BAN, id)));
        }
        e.add(new Menu.Entry("Homes", Material.RED_BED, "Ver as homes de " + name + ", ir até elas ou apagar.",
                () -> homes.openPlayerHomes(p, id, () -> openPlayer(p, id))));
        e.add(back("Volta à lista de jogadores.", () -> openPlayers(p)));
        plugin.menus().open(p, new Menu("Gerenciar " + name, "O que fazer com " + name + "?", e));
    }

    /** Instant teleport to a player, no warmup and no cooldown, in any world. */
    private void goTo(Player p, UUID id) {
        if (!allowed(p)) return;
        Player t = online(p, id);
        if (t == null) return;
        plugin.getLogger().info(p.getName() + " teleportou até " + t.getName());
        p.teleportAsync(t.getLocation()).thenAccept(ok -> {
            if (ok) Msg.ok(p, "Você foi até " + t.getName() + ".");
            else Msg.err(p, "Não deu para teleportar.");
        });
    }

    // ------------------------------------------------------------------ views
    private void viewInventory(Player p, UUID id) {
        if (!allowed(p)) return;
        Player t = online(p, id);
        if (t == null) return;
        plugin.getLogger().info(p.getName() + " abriu o inventário de " + t.getName());
        InspectMenu.openInventory(p, t, () -> openPlayer(p, id));
    }

    private void viewEnder(Player p, UUID id) {
        if (!allowed(p)) return;
        Player t = online(p, id);
        if (t == null) return;
        plugin.getLogger().info(p.getName() + " abriu o baú do ender de " + t.getName());
        InspectMenu.openEnder(p, t, () -> openPlayer(p, id));
    }

    // ------------------------------------------------------------------ kick
    private void askKick(Player p, UUID id) {
        Player t = online(p, id);
        if (t == null) return;
        String name = t.getName();
        plugin.menus().ask(p, "Expulsar " + name, "Qual o motivo da expulsão de " + name + "?", "ex.: spam", true,
                reason -> {
                    if (online(p, id) == null) return;
                    run(p, withReason("kick " + name, reason));
                    openPlayers(p);
                },
                () -> openPlayer(p, id));
    }

    // ------------------------------------------------------------------ ban / mute: time, then reason
    private void openDuration(Player p, Punishments.Kind kind, UUID id) {
        if (!allowed(p)) return;
        Player t = online(p, id);
        if (t == null) return;
        boolean ban = kind == Punishments.Kind.BAN;
        List<Menu.Entry> e = new ArrayList<>();
        for (Duration d : DURATIONS) {
            e.add(new Menu.Entry(d.label(), d.icon(), (ban ? "Banir " : "Silenciar ") + t.getName() + ": " + d.label() + ".",
                    () -> askReason(p, kind, id, d)));
        }
        e.add(back("Volta ao jogador.", () -> openPlayer(p, id)));
        plugin.menus().open(p, new Menu((ban ? "Banir " : "Silenciar ") + t.getName(), "Por quanto tempo?", e));
    }

    private void askReason(Player p, Punishments.Kind kind, UUID id, Duration d) {
        Player t = online(p, id);
        if (t == null) return;
        boolean ban = kind == Punishments.Kind.BAN;
        String name = t.getName();
        plugin.menus().ask(p, ban ? "Banir " + name : "Silenciar " + name,
                "Qual o motivo para " + (ban ? "banir " : "silenciar ") + name + " (" + d.label() + ")?", "ex.: grief", true,
                reason -> apply(p, kind, id, d, reason),
                () -> openDuration(p, kind, id));
    }

    private void apply(Player p, Punishments.Kind kind, UUID id, Duration d, String reason) {
        if (!allowed(p)) return;
        Player t = online(p, id);
        if (t == null) return;
        String name = t.getName();
        String base;
        if (kind == Punishments.Kind.BAN) base = d.token().isEmpty() ? "ban " + name : "tempban " + name + " " + d.token();
        else base = d.token().isEmpty() ? "mute " + name : "mute " + name + " " + d.token();
        run(p, withReason(base, reason));
        if (kind == Punishments.Kind.BAN) openPlayers(p); // the banned player was kicked
        else openPlayer(p, id);
    }

    private static String withReason(String command, String reason) {
        String why = reason == null ? "" : reason.trim();
        return why.isEmpty() ? command : command + " " + why;
    }

    // ------------------------------------------------------------------ reports
    private void openReports(Player p) {
        if (!allowed(p)) return;
        java.util.List<br.asthen.essentials.core.Reports.Report> all;
        try {
            all = plugin.reports().list();
        } catch (IllegalStateException ex) {
            Msg.err(p, "Não consegui ler as denúncias. Veja o console.");
            plugin.getLogger().warning(ex.getMessage());
            return;
        }
        List<Menu.Entry> e = new ArrayList<>();
        StringBuilder content = new StringBuilder("Mais recentes primeiro. Clique para gerenciar o denunciado (se estiver online).\n");
        for (var r : all) {
            Player alvo = Bukkit.getPlayerExact(r.suspeito());
            e.add(new Menu.Entry(r.suspeito(), Material.BOOK,
                    "Denunciado por: " + r.denunciante() + "\nMotivo: " + r.motivo() + "\n" + r.quando()
                            + (alvo == null ? "\n(offline)" : "\n(online) Clique para gerenciar."),
                    () -> {
                        Player t = Bukkit.getPlayerExact(r.suspeito());
                        if (t == null) {
                            Msg.err(p, r.suspeito() + " não está online.");
                            openReports(p);
                        } else {
                            openPlayer(p, t.getUniqueId());
                        }
                    }));
            content.append("\n").append(r.suspeito()).append(" <- ").append(r.denunciante()).append(": ").append(r.motivo());
            if (e.size() >= 44) break;
        }
        if (e.isEmpty()) content = new StringBuilder("Nenhuma denúncia ainda.");
        e.add(back("Volta ao painel.", () -> openMain(p)));
        plugin.menus().open(p, new Menu("Denúncias (" + all.size() + ")", content.toString(), e));
    }

    // ------------------------------------------------------------------ bans / mutes lists
    private void openPunished(Player p, Punishments.Kind kind) {
        if (!allowed(p)) return;
        boolean ban = kind == Punishments.Kind.BAN;
        long now = System.currentTimeMillis();
        List<Menu.Entry> e = new ArrayList<>();
        StringBuilder content = new StringBuilder(ban ? "Clique em um nome para remover o banimento.\n" : "Clique em um nome para remover o silêncio.\n");
        for (Punishments.Entry en : plugin.punishments().list(kind)) {
            String left = en.permanent() ? "Permanente" : "Restam " + Punishments.formatDuration(en.expiresAt() - now);
            e.add(new Menu.Entry(en.name(), ban ? Material.BARRIER : Material.PAPER,
                    "Motivo: " + en.reason() + "\nPor: " + en.by() + "\n" + left + "\nClique para REMOVER.", () -> {
                run(p, (ban ? "unban " : "unmute ") + en.name());
                openPunished(p, kind);
            }));
            content.append("\n").append(en.name()).append(" - ").append(left).append(" - ").append(en.reason());
            if (e.size() >= 44) break;
        }
        if (e.isEmpty()) content = new StringBuilder(ban ? "Ninguém está banido." : "Ninguém está silenciado.");
        e.add(back("Volta ao painel.", () -> openMain(p)));
        plugin.menus().open(p, new Menu(ban ? "Banidos" : "Silenciados", content.toString(), e));
    }
}
