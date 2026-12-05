package br.asthen.essentials.bukkit;

import br.asthen.essentials.core.Loc;
import br.asthen.essentials.core.Places;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Admin view of players' homes (online or not): see them, go there, delete them. */
final class AdminHomes {
    private final AsthenEssentials plugin;

    AdminHomes(AsthenEssentials plugin) {
        this.plugin = plugin;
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

    private static String where(Loc l) {
        return l.world() + " " + (int) l.x() + ", " + (int) l.y() + ", " + (int) l.z();
    }

    private Menu.Entry back(String label, Runnable to) {
        return new Menu.Entry("Voltar", Material.ARROW, label, to);
    }

    /** Everyone who has homes. */
    void openOwners(Player p, Runnable back) {
        if (!allowed(p)) return;
        List<UUID> owners = new ArrayList<>(plugin.places().owners());
        owners.sort((a, b) -> nameOf(a).compareToIgnoreCase(nameOf(b)));
        List<Menu.Entry> e = new ArrayList<>();
        for (UUID id : owners) {
            int n = plugin.places().homeNames(id).size();
            e.add(new Menu.Entry(nameOf(id), Material.RED_BED, n + (n == 1 ? " home" : " homes") + "\nClique para ver.",
                    () -> openPlayerHomes(p, id, () -> openOwners(p, back))));
            if (e.size() >= 44) break;
        }
        e.add(back("Volta ao painel.", back));
        plugin.menus().open(p, new Menu("Homes dos jogadores", e.size() == 1 ? "Ninguém tem homes ainda." : "Escolha um jogador:", e));
    }

    void openPlayerHomes(Player p, UUID id, Runnable back) {
        if (!allowed(p)) return;
        String owner = nameOf(id);
        List<Menu.Entry> e = new ArrayList<>();
        for (String h : plugin.places().homeNames(id)) {
            Loc l = plugin.places().home(id, h);
            if (l == null) continue;
            e.add(new Menu.Entry(h, Material.RED_BED, where(l) + "\nClique para ir ou apagar.", () -> openHome(p, id, h, back)));
            if (e.size() >= 44) break;
        }
        e.add(back("Volta.", back));
        plugin.menus().open(p, new Menu("Homes de " + owner, e.size() == 1 ? owner + " não tem homes." : "Escolha uma home:", e));
    }

    private void openHome(Player p, UUID id, String name, Runnable back) {
        if (!allowed(p)) return;
        Loc l = plugin.places().home(id, name);
        String owner = nameOf(id);
        if (l == null) {
            openPlayerHomes(p, id, back);
            return;
        }
        List<Menu.Entry> e = new ArrayList<>();
        e.add(new Menu.Entry("Ir até a home", Material.ENDER_PEARL, "Teleporta você na hora.", () -> {
            Location loc = Teleporter.toLocation(l);
            if (loc == null) {
                Msg.err(p, "O mundo dessa home não está carregado.");
                return;
            }
            plugin.getLogger().info("[Admin homes] " + p.getName() + " foi até a home " + name + " de " + owner);
            p.teleportAsync(loc);
        }));
        e.add(new Menu.Entry("Apagar home", Material.TNT, "Remove a home " + name + " de " + owner + ".", () -> {
            List<Menu.Entry> c = new ArrayList<>();
            c.add(new Menu.Entry("Confirmar", Material.LIME_CONCRETE, "Apagar a home " + name + " de " + owner + "?", () -> {
                if (plugin.places().delHome(id, name) == Places.Result.OK) {
                    Msg.ok(p, "Home " + name + " de " + owner + " apagada.");
                    plugin.getLogger().info("[Admin homes] " + p.getName() + " apagou a home " + name + " de " + owner);
                } else {
                    Msg.err(p, "Essa home não existe mais.");
                }
                openPlayerHomes(p, id, back);
            }));
            c.add(new Menu.Entry("Cancelar", Material.RED_CONCRETE, "Voltar sem apagar.", () -> openHome(p, id, name, back)));
            plugin.menus().open(p, new Menu("Apagar home", "Apagar a home " + name + " de " + owner + "?", c));
        }));
        e.add(back("Volta às homes.", () -> openPlayerHomes(p, id, back)));
        plugin.menus().open(p, new Menu("Home " + name, owner + " | " + where(l), e));
    }
}
