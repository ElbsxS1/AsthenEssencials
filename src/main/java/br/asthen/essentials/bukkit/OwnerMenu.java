package br.asthen.essentials.bukkit;

import br.asthen.essentials.core.Names;
import br.asthen.essentials.core.Powers;
import br.asthen.essentials.core.Ranks;
import br.asthen.essentials.core.Ranks.Rank;
import br.asthen.essentials.core.Ranks.Result;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** The owners' menu: create ranks (tags), choose what each rank can do, give them to players, manage owners. */
final class OwnerMenu {
    private final AsthenEssentials plugin;
    private final RankService service;

    OwnerMenu(AsthenEssentials plugin, RankService service) {
        this.plugin = plugin;
        this.service = service;
    }

    private Ranks ranks() {
        return plugin.ranks();
    }

    static String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? id.toString().substring(0, 8) : n;
    }

    static String modeName(String mode) {
        return switch (mode) {
            case "survival" -> "Sobrevivência";
            case "creative" -> "Criativo";
            case "adventure" -> "Aventura";
            case "spectator" -> "Espectador";
            default -> mode;
        };
    }

    private static String plain(Rank r) {
        return Names.plainTag(Names.normalizeTag(r.tag()));
    }

    /** Every click re-checks that the player is still an owner. */
    private Menu.Entry entry(Player p, String label, Material icon, String description, Runnable action) {
        return new Menu.Entry(label, icon, description, () -> {
            if (!service.isOwner(p)) {
                Msg.err(p, "Só os donos do servidor podem usar isso.");
                return;
            }
            action.run();
        });
    }

    private Menu.Entry back(Player p, String to, Runnable action) {
        return entry(p, "Voltar", Material.ARROW, to, action);
    }

    private void show(Player p, String title, String content, List<Menu.Entry> entries) {
        plugin.menus().open(p, new Menu(title, content, entries));
    }

    private void result(Player p, Result r, Runnable then) {
        if (r == Result.OK) service.applyAll();
        else Msg.err(p, RankService.text(r));
        then.run();
    }

    // ------------------------------------------------------------------ main
    void open(Player p) {
        if (!service.isOwner(p)) {
            Msg.err(p, "Só os donos do servidor podem usar isso.");
            return;
        }
        List<Menu.Entry> e = new ArrayList<>();
        e.add(entry(p, "Cargos", Material.NAME_TAG, "Ver e configurar os cargos (tags) e seus poderes.", () -> ranksList(p)));
        e.add(entry(p, "Criar cargo", Material.WRITABLE_BOOK, "Cria uma tag nova (Staff, Adm...).", () -> askCreate(p)));
        e.add(entry(p, "Dar ou tirar cargo", Material.PLAYER_HEAD, "Escolhe um jogador e o cargo dele.", () ->
                pickPlayer(p, "Dar cargo a quem?", id -> pickRank(p, id), () -> open(p))));
        e.add(entry(p, "Donos", Material.NETHER_STAR, "Ver, adicionar e remover donos.", () -> owners(p)));
        e.add(entry(p, "Aplicar agora", Material.COMPARATOR, "Reaplica os poderes em todos os jogadores online.", () -> {
            service.applyAll();
            Msg.ok(p, "Poderes reaplicados.");
            open(p);
        }));
        show(p, "Menu dos donos", "Só donos veem isto.\nCargos: " + ranks().list().size() + " | Donos: " + ranks().owners().size(), e);
    }

    // ------------------------------------------------------------------ ranks
    private void ranksList(Player p) {
        List<Menu.Entry> e = new ArrayList<>();
        for (Rank r : ranks().list()) {
            e.add(entry(p, r.id() + " [" + plain(r) + "]", Material.NAME_TAG,
                    "Prioridade " + r.priority() + " | " + ranks().holdersOf(r.id()).size() + " jogador(es)", () -> rank(p, r.id())));
        }
        e.add(back(p, "Menu dos donos", () -> open(p)));
        show(p, "Cargos", "Clique em um cargo para configurar.", e);
    }

    private void askCreate(Player p) {
        plugin.menus().ask(p, "Criar cargo", "Nome do cargo (minúsculas, sem espaço, ex: staff):", "staff", false, rawId -> {
            String id = rawId.toLowerCase();
            if (!Ranks.validId(id.toLowerCase())) {
                Msg.err(p, RankService.text(Result.INVALID));
                open(p);
                return;
            }
            plugin.menus().ask(p, "Tag do cargo", "Tag que aparece no nome (até 6 letras; cores com & ou §, ex: &b&lSTAFF):", "&bSTAFF", false, tag ->
                    result(p, ranks().create(id, tag), () -> {
                        if (ranks().get(id) != null) rank(p, id);
                        else open(p);
                    }), () -> open(p));
        }, () -> open(p));
    }

    private void rank(Player p, String id) {
        Rank r = ranks().get(id);
        if (r == null) {
            ranksList(p);
            return;
        }
        boolean owner = id.equals(Ranks.OWNER_RANK);
        List<Menu.Entry> e = new ArrayList<>();
        e.add(entry(p, "Mudar tag", Material.NAME_TAG, "Atual: " + r.tag(), () ->
                plugin.menus().ask(p, "Tag", "Nova tag para " + id + " (ex: &6&lADM):", r.tag(), false, t ->
                        result(p, ranks().setTag(id, t), () -> rank(p, id)), () -> rank(p, id))));
        if (!owner) {
            e.add(entry(p, "Prioridade: " + r.priority(), Material.CLOCK, "Maior = aparece antes e vale mais.", () -> askNumber(p, id,
                    "Prioridade (0 a 999):", n -> ranks().setPriority(id, n))));
            e.add(entry(p, "Poderes", Material.COMPARATOR, "Teleporte, painel admin, voar, dar itens...", () -> powers(p, id)));
            e.add(entry(p, "Modos de jogo", Material.BEDROCK, "Permitidos: " + modes(r), () -> modes(p, id)));
            e.add(entry(p, "Homes extras: " + r.extraHomes(), Material.RED_BED, "Soma ao limite normal de homes.", () -> askNumber(p, id,
                    "Quantas homes a mais? (0 a 500)", n -> ranks().setExtraHomes(id, n))));
            e.add(entry(p, "Permissões extras (" + r.extraPerms().size() + ")", Material.WRITABLE_BOOK,
                    "Qualquer permissão do servidor, ex: minecraft.command.kill", () -> perms(p, id)));
        }
        e.add(entry(p, "Jogadores com o cargo", Material.PLAYER_HEAD, ranks().holdersOf(id).size() + " jogador(es).", () -> holders(p, id)));
        if (!owner) {
            e.add(entry(p, "Dar a um jogador", Material.LIME_DYE, "Escolhe quem recebe o cargo " + id + ".", () ->
                    pickPlayer(p, "Dar " + id + " a quem?", u -> result(p, ranks().give(u, id), () -> rank(p, id)), () -> rank(p, id))));
            e.add(entry(p, "Apagar cargo", Material.TNT, "Quem tem este cargo fica sem cargo.", () -> confirm(p,
                    "Apagar o cargo " + id + "?", () -> result(p, ranks().delete(id), () -> ranksList(p)), () -> rank(p, id))));
        }
        e.add(back(p, "Lista de cargos", () -> ranksList(p)));
        show(p, "Cargo " + id, "Tag: [" + plain(r) + "]\nPrioridade: " + r.priority() + "\nPoderes: " + (owner ? "todos os normais" : r.powers().size())
                + "\nModos: " + modes(r) + "\nHomes extras: " + r.extraHomes(), e);
    }

    private static String modes(Rank r) {
        if (r.gamemodes().isEmpty()) return "nenhum";
        List<String> n = new ArrayList<>();
        for (String m : r.gamemodes()) n.add(modeName(m));
        return String.join(", ", n);
    }

    private interface NumberAction {
        Result apply(int n);
    }

    private void askNumber(Player p, String id, String question, NumberAction action) {
        plugin.menus().ask(p, "Número", question, "0", false, s -> {
            try {
                result(p, action.apply(Integer.parseInt(s.trim())), () -> rank(p, id));
            } catch (NumberFormatException ex) {
                Msg.err(p, "Use um número.");
                rank(p, id);
            }
        }, () -> rank(p, id));
    }

    private void powers(Player p, String id) {
        Rank r = ranks().get(id);
        if (r == null) {
            ranksList(p);
            return;
        }
        List<Menu.Entry> e = new ArrayList<>();
        for (Powers power : Powers.values()) {
            boolean on = r.powers().contains(power);
            e.add(entry(p, (on ? "LIGADO: " : "DESLIGADO: ") + power.label(), on ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                    power.description() + "\nClique para " + (on ? "desligar." : "ligar."),
                    () -> result(p, ranks().setPower(id, power, !on), () -> powers(p, id))));
        }
        e.add(back(p, "Cargo " + id, () -> rank(p, id)));
        show(p, "Poderes de " + id, "Clique para ligar ou desligar.", e);
    }

    private void modes(Player p, String id) {
        Rank r = ranks().get(id);
        if (r == null) {
            ranksList(p);
            return;
        }
        List<Menu.Entry> e = new ArrayList<>();
        for (String mode : Ranks.MODES) {
            boolean on = r.gamemodes().contains(mode);
            e.add(entry(p, (on ? "PERMITIDO: " : "BLOQUEADO: ") + modeName(mode), on ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                    "Pela vara (agachado + direito), pelo painel ou /modo, este cargo " + (on ? "pode" : "não pode") + " usar o modo " + modeName(mode) + ".\nClique para trocar.",
                    () -> result(p, ranks().setMode(id, mode, !on), () -> modes(p, id))));
        }
        e.add(back(p, "Cargo " + id, () -> rank(p, id)));
        show(p, "Modos de " + id, "Marque os modos que o cargo pode usar.\nA vara e o /modo alternam entre os marcados.\nSe nenhum estiver marcado, o cargo não troca de modo.", e);
    }

    private void perms(Player p, String id) {
        Rank r = ranks().get(id);
        if (r == null) {
            ranksList(p);
            return;
        }
        List<Menu.Entry> e = new ArrayList<>();
        e.add(entry(p, "Adicionar permissão", Material.LIME_DYE, "Ex: minecraft.command.kill", () ->
                plugin.menus().ask(p, "Permissão", "Nome da permissão:", "minecraft.command.kill", false, n ->
                        result(p, ranks().addPerm(id, n), () -> perms(p, id)), () -> perms(p, id))));
        for (String node : r.extraPerms()) {
            e.add(entry(p, node, Material.RED_DYE, "Clique para remover.", () -> result(p, ranks().removePerm(id, node), () -> perms(p, id))));
        }
        e.add(back(p, "Cargo " + id, () -> rank(p, id)));
        show(p, "Permissões de " + id, "Poderes avançados: qualquer permissão do servidor.", e);
    }

    private void holders(Player p, String id) {
        boolean owner = id.equals(Ranks.OWNER_RANK);
        List<Menu.Entry> e = new ArrayList<>();
        for (UUID u : ranks().holdersOf(id)) {
            String name = nameOf(u);
            e.add(entry(p, name, Material.PLAYER_HEAD, owner ? "Clique para remover dos donos." : "Clique para tirar o cargo.", () -> confirm(p,
                    (owner ? "Remover " + name + " dos donos?" : "Tirar o cargo de " + name + "?"),
                    () -> result(p, owner ? ranks().removeOwner(u) : ranks().take(u), () -> holders(p, id)), () -> holders(p, id))));
        }
        if (e.isEmpty()) e.add(entry(p, "Ninguém tem este cargo", Material.BARRIER, "", () -> holders(p, id)));
        e.add(back(p, "Cargo " + id, () -> rank(p, id)));
        show(p, "Jogadores: " + id, "Clique em um jogador para tirar o cargo.", e);
    }

    // ------------------------------------------------------------------ players
    private void pickPlayer(Player p, String title, Consumer<UUID> then, Runnable cancel) {
        List<Menu.Entry> e = new ArrayList<>();
        int shown = 0;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (shown++ >= 40) break;
            e.add(entry(p, o.getName(), Material.PLAYER_HEAD, "Clique para escolher.", () -> then.accept(o.getUniqueId())));
        }
        e.add(entry(p, "Digitar o nick", Material.WRITABLE_BOOK, "Para jogadores que estão offline.", () ->
                plugin.menus().ask(p, "Jogador", "Nick do jogador (ele precisa já ter entrado no servidor):", "Nick", false, n -> {
                    Player on = Bukkit.getPlayerExact(n);
                    org.bukkit.OfflinePlayer off = on != null ? on : Bukkit.getOfflinePlayer(n);
                    if (on == null && !off.hasPlayedBefore()) {
                        Msg.err(p, "Jogador não encontrado.");
                        cancel.run();
                        return;
                    }
                    then.accept(off.getUniqueId());
                }, cancel)));
        e.add(back(p, "Voltar", cancel));
        show(p, title, "Escolha o jogador.", e);
    }

    private void pickRank(Player p, UUID target) {
        String name = nameOf(target);
        Rank current = ranks().rankOf(target);
        List<Menu.Entry> e = new ArrayList<>();
        boolean isOwner = ranks().isOwner(target);
        for (Rank r : ranks().list()) {
            if (isOwner || r.id().equals(Ranks.OWNER_RANK)) continue;
            e.add(entry(p, r.id() + " [" + plain(r) + "]", Material.NAME_TAG, "Dar este cargo a " + name + ".", () ->
                    result(p, ranks().give(target, r.id()), () -> open(p))));
        }
        if (current != null && !isOwner) {
            e.add(entry(p, "Tirar o cargo", Material.RED_DYE, name + " tem o cargo " + current.id() + ".", () ->
                    result(p, ranks().take(target), () -> open(p))));
        }
        e.add(back(p, "Menu dos donos", () -> open(p)));
        show(p, "Cargo de " + name, isOwner ? RankService.text(Result.IS_OWNER)
                : current == null ? "Sem cargo agora." : "Cargo atual: " + current.id(), e);
    }

    // ------------------------------------------------------------------ owners
    private void owners(Player p) {
        List<Menu.Entry> e = new ArrayList<>();
        e.add(entry(p, "Adicionar dono", Material.NETHER_STAR, "Dá ao jogador poder total. Cuidado!", () ->
                pickPlayer(p, "Quem vira dono?", u -> confirm(p, "Tornar " + nameOf(u) + " dono?",
                        () -> result(p, ranks().addOwner(u), () -> owners(p)), () -> owners(p)), () -> owners(p))));
        for (UUID u : ranks().owners()) {
            String name = nameOf(u);
            e.add(entry(p, name, Material.PLAYER_HEAD, "Clique para remover dos donos.", () -> confirm(p, "Remover " + name + " dos donos?",
                    () -> result(p, ranks().removeOwner(u), () -> owners(p)), () -> owners(p))));
        }
        e.add(back(p, "Menu dos donos", () -> open(p)));
        show(p, "Donos", "Donos têm todos os poderes e são os únicos que usam /dono.", e);
    }

    private void confirm(Player p, String question, Runnable yes, Runnable no) {
        List<Menu.Entry> e = new ArrayList<>();
        e.add(entry(p, "Sim, confirmar", Material.LIME_CONCRETE, question, yes));
        e.add(entry(p, "Não, voltar", Material.RED_CONCRETE, "Cancelar.", no));
        show(p, "Confirmar", question, e);
    }
}
