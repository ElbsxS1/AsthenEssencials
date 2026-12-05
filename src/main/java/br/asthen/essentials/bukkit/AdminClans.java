package br.asthen.essentials.bukkit;

import br.asthen.essentials.core.Clans;
import br.asthen.essentials.core.Clans.Info;
import br.asthen.essentials.core.Loc;
import br.asthen.essentials.core.Names;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Admin control of every clan: see members and warps, rename, delete, change leader and vice-leaders, remove
 * members, and ban players from the clan system. Admins are never held back by the clan cooldowns.
 */
final class AdminClans {
    private final AsthenEssentials plugin;
    private final AdminMenu panel;

    AdminClans(AsthenEssentials plugin, AdminMenu panel) {
        this.plugin = plugin;
        this.panel = panel;
    }

    private Clans store() {
        return plugin.clans();
    }

    private boolean allowed(Player p) {
        if (p.hasPermission(AdminItem.PERMISSION)) return true;
        Msg.err(p, "Sem permissão.");
        return false;
    }

    private static String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? id.toString() : n;
    }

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

    /** Tells the admin the result and logs successful changes. Returns true on OK. */
    private boolean result(Player p, Clans.Result r, String ok, String log) {
        if (r == Clans.Result.OK) {
            Msg.ok(p, ok);
            plugin.getLogger().info("[Admin clãs] " + p.getName() + " " + log);
            return true;
        }
        Msg.err(p, plugin.clanService().text(r));
        return false;
    }

    private void tell(UUID id, String message) {
        Player t = Bukkit.getPlayer(id);
        if (t != null) Msg.info(t, message);
    }

    // ------------------------------------------------------------------ list of clans
    void openList(Player p) {
        if (!allowed(p)) return;
        List<Menu.Entry> e = new ArrayList<>();
        for (String n : store().names()) {
            Info i = store().info(n);
            if (i == null) continue;
            String tag = i.tag().isEmpty() ? "" : " [" + Names.plainTag(i.tag()) + "]";
            e.add(new Menu.Entry(i.name() + tag, Material.WHITE_BANNER,
                    i.members().size() + " membros | líder " + nameOf(i.leader()) + "\nClique para gerenciar.",
                    () -> openClan(p, i.name())));
            if (e.size() >= 43) break;
        }
        e.add(new Menu.Entry("Banidos dos clãs", Material.BARRIER, "Jogadores impedidos de entrar ou criar clãs.", () -> openBans(p)));
        e.add(back("Volta ao painel.", () -> panel.openMain(p)));
        open(p, "Clãs (" + store().names().size() + ")", e.size() == 2 ? "Ainda não há clãs." : "Escolha um clã:", e);
    }

    // ------------------------------------------------------------------ one clan
    private void openClan(Player p, String clan) {
        if (!allowed(p)) return;
        Info i = store().info(clan);
        if (i == null) {
            openList(p);
            return;
        }
        StringBuilder c = new StringBuilder();
        c.append("Líder: ").append(nameOf(i.leader())).append("\nMembros: ").append(i.members().size());
        if (!i.vices().isEmpty()) {
            List<String> vs = new ArrayList<>();
            for (UUID id : i.vices()) vs.add(nameOf(id));
            c.append("\nVice-líderes: ").append(String.join(", ", vs));
        }
        if (!i.tag().isEmpty()) c.append("\nTag: ").append(Names.plainTag(i.tag()));
        if (!i.bio().isEmpty()) c.append("\n").append(i.bio());
        c.append("\nWarps: ").append(i.warps().isEmpty() ? "nenhuma" : String.join(", ", i.warps()));
        List<Menu.Entry> e = new ArrayList<>();
        e.add(new Menu.Entry("Membros", Material.PLAYER_HEAD, "Cargos, expulsar e banir dos clãs.", () -> openMembers(p, i.name())));
        e.add(new Menu.Entry("Warps", Material.ENDER_PEARL, "Ver, ir até elas e apagar.", () -> openWarps(p, i.name())));
        e.add(new Menu.Entry("Renomear", Material.WRITABLE_BOOK, "Sem esperar a semana.", () -> askRename(p, i.name())));
        e.add(new Menu.Entry("Deletar clã", Material.TNT, "Apaga o clã para todos.",
                () -> confirm(p, "Deletar clã", "Apagar o clã " + i.name() + "?", () -> {
                    Info now = store().info(i.name());
                    if (result(p, store().adminDelete(i.name()), "Clã " + i.name() + " deletado.", "deletou o clã " + i.name()) && now != null) {
                        for (UUID id : now.members()) tell(id, "O clã " + now.name() + " foi deletado por um admin.");
                    }
                    openList(p);
                }, () -> openClan(p, i.name()))));
        e.add(back("Volta à lista de clãs.", () -> openList(p)));
        open(p, "Clã " + i.name(), c.toString(), e);
    }

    private void askRename(Player p, String clan) {
        plugin.menus().ask(p, "Renomear " + clan, "Novo nome para o clã " + clan + ":", "Novo nome", false, name -> {
            Clans.Result r = store().adminRename(clan, name);
            if (result(p, r, "Clã renomeado para " + name + ".", "renomeou o clã " + clan + " para " + name)) openClan(p, name);
            else openClan(p, clan);
        }, () -> openClan(p, clan));
    }

    // ------------------------------------------------------------------ members
    private String role(Info i, UUID id) {
        if (id.equals(i.leader())) return "Líder";
        return i.vices().contains(id) ? "Vice-líder" : "Membro";
    }

    private void openMembers(Player p, String clan) {
        if (!allowed(p)) return;
        Info i = store().info(clan);
        if (i == null) {
            openList(p);
            return;
        }
        List<Menu.Entry> e = new ArrayList<>();
        for (UUID id : i.members()) {
            e.add(new Menu.Entry(nameOf(id), Material.PLAYER_HEAD, role(i, id) + "\nClique para gerenciar.",
                    () -> openMember(p, i.name(), id)));
            if (e.size() >= 44) break;
        }
        e.add(back("Volta ao clã.", () -> openClan(p, i.name())));
        open(p, "Membros de " + i.name(), i.members().size() + " membros", e);
    }

    private void openMember(Player p, String clan, UUID id) {
        if (!allowed(p)) return;
        Info i = store().info(clan);
        if (i == null || !i.members().contains(id)) {
            openMembers(p, clan);
            return;
        }
        String n = nameOf(id);
        boolean leader = id.equals(i.leader());
        List<Menu.Entry> e = new ArrayList<>();
        if (leader) {
            e.add(new Menu.Entry("Tirar a liderança", Material.CROSSBOW, "Escolha quem assume; " + n + " continua no clã como membro.",
                    () -> openSuccessor(p, i.name())));
        } else {
            e.add(new Menu.Entry("Tornar líder", Material.GOLD_INGOT, n + " assume a liderança; o líder atual vira membro.",
                    () -> confirm(p, "Trocar líder", "Passar a liderança de " + i.name() + " para " + n + "?", () -> giveLead(p, i.name(), id),
                            () -> openMember(p, i.name(), id))));
            boolean vice = i.vices().contains(id);
            e.add(new Menu.Entry(vice ? "Tirar de vice-líder" : "Tornar vice-líder", Material.RED_DYE, vice ? "Volta a membro comum." : "Cargo de vice-líder.", () -> {
                Clans.Result r = store().adminSetVice(i.name(), id, !vice);
                result(p, r, vice ? n + " não é mais vice-líder." : n + " agora é vice-líder.",
                        (vice ? "tirou o vice de " : "deu vice a ") + n + " no clã " + i.name());
                openMember(p, i.name(), id);
            }));
            e.add(new Menu.Entry("Expulsar do clã", Material.LEATHER_BOOTS, "Remove " + n + " do clã.",
                    () -> confirm(p, "Expulsar", "Expulsar " + n + " de " + i.name() + "?", () -> {
                        if (result(p, store().adminKick(i.name(), id), n + " foi expulso.", "expulsou " + n + " do clã " + i.name())) {
                            tell(id, "Um admin removeu você do clã " + i.name() + ".");
                        }
                        openMembers(p, i.name());
                    }, () -> openMember(p, i.name(), id))));
        }
        e.add(new Menu.Entry("Banir dos clãs", Material.BARRIER, leader ? "Tire a liderança antes de banir." : "Sai do clã e não pode entrar nem criar clãs.",
                () -> {
                    if (leader) {
                        Msg.err(p, "Passe a liderança antes de banir o líder.");
                        openMember(p, i.name(), id);
                        return;
                    }
                    confirm(p, "Banir dos clãs", "Banir " + n + " do sistema de clãs?", () -> {
                        if (result(p, store().adminBan(id), n + " foi banido dos clãs.", "baniu " + n + " dos clãs")) {
                            tell(id, "Você foi banido do sistema de clãs.");
                        }
                        openMembers(p, i.name());
                    }, () -> openMember(p, i.name(), id));
                }));
        e.add(back("Volta aos membros.", () -> openMembers(p, i.name())));
        open(p, n, role(i, id) + " do clã " + i.name(), e);
    }

    private void openSuccessor(Player p, String clan) {
        Info i = store().info(clan);
        if (i == null) {
            openList(p);
            return;
        }
        List<Menu.Entry> e = new ArrayList<>();
        for (UUID id : i.members()) {
            if (id.equals(i.leader())) continue;
            String n = nameOf(id);
            e.add(new Menu.Entry(n, Material.PLAYER_HEAD, role(i, id) + "\nClique para dar a liderança.",
                    () -> confirm(p, "Novo líder", "Passar a liderança de " + i.name() + " para " + n + "?", () -> giveLead(p, i.name(), id),
                            () -> openSuccessor(p, i.name()))));
            if (e.size() >= 44) break;
        }
        e.add(back("Volta ao líder.", () -> openMember(p, i.name(), i.leader())));
        open(p, "Novo líder de " + i.name(), e.size() == 1 ? "Só o líder está no clã. Delete o clã se quiser removê-lo." : "Quem assume?", e);
    }

    private void giveLead(Player p, String clan, UUID id) {
        Info before = store().info(clan);
        if (result(p, store().adminSetLeader(clan, id), nameOf(id) + " é o novo líder.", "passou a liderança do clã " + clan + " para " + nameOf(id))
                && before != null) {
            tell(id, "Você agora é o líder do clã " + clan + ".");
            tell(before.leader(), "Um admin tirou a sua liderança do clã " + clan + ".");
        }
        openMembers(p, clan);
    }

    // ------------------------------------------------------------------ warps
    private void openWarps(Player p, String clan) {
        if (!allowed(p)) return;
        Info i = store().info(clan);
        if (i == null) {
            openList(p);
            return;
        }
        List<Menu.Entry> e = new ArrayList<>();
        for (String w : i.warps()) {
            Loc l = store().adminWarp(i.name(), w);
            String where = l == null ? "?" : l.world() + " " + (int) l.x() + ", " + (int) l.y() + ", " + (int) l.z();
            e.add(new Menu.Entry(w, Material.ENDER_PEARL, where + "\nClique para ir ou apagar.", () -> openWarp(p, i.name(), w)));
            if (e.size() >= 44) break;
        }
        e.add(back("Volta ao clã.", () -> openClan(p, i.name())));
        open(p, "Warps de " + i.name(), i.warps().isEmpty() ? "O clã não tem warps." : "Escolha uma warp:", e);
    }

    private void openWarp(Player p, String clan, String warp) {
        Loc l = store().adminWarp(clan, warp);
        if (l == null) {
            openWarps(p, clan);
            return;
        }
        List<Menu.Entry> e = new ArrayList<>();
        e.add(new Menu.Entry("Ir até a warp", Material.ENDER_PEARL, "Teleporta você na hora.", () -> {
            Location loc = Teleporter.toLocation(l);
            if (loc == null) {
                Msg.err(p, "O mundo dessa warp não está carregado.");
            } else {
                plugin.getLogger().info("[Admin clãs] " + p.getName() + " foi até a warp " + warp + " do clã " + clan);
                p.teleportAsync(loc);
            }
        }));
        e.add(new Menu.Entry("Apagar warp", Material.TNT, "Remove a warp " + warp + ".",
                () -> confirm(p, "Apagar warp", "Apagar a warp " + warp + " de " + clan + "?", () -> {
                    result(p, store().adminDelWarp(clan, warp), "Warp apagada.", "apagou a warp " + warp + " do clã " + clan);
                    openWarps(p, clan);
                }, () -> openWarp(p, clan, warp))));
        e.add(back("Volta às warps.", () -> openWarps(p, clan)));
        open(p, "Warp " + warp, l.world() + " " + (int) l.x() + ", " + (int) l.y() + ", " + (int) l.z(), e);
    }

    // ------------------------------------------------------------------ clan bans
    private void openBans(Player p) {
        if (!allowed(p)) return;
        List<Menu.Entry> e = new ArrayList<>();
        for (UUID id : store().bannedList()) {
            String n = nameOf(id);
            e.add(new Menu.Entry(n, Material.BARRIER, "Clique para REMOVER o banimento dos clãs.", () -> {
                result(p, store().adminUnban(id), n + " pode usar os clãs de novo.", "tirou " + n + " da lista de banidos dos clãs");
                openBans(p);
            }));
            if (e.size() >= 44) break;
        }
        e.add(back("Volta aos clãs.", () -> openList(p)));
        open(p, "Banidos dos clãs", e.size() == 1 ? "Ninguém está banido dos clãs." : "Clique para remover o banimento.", e);
    }
}
