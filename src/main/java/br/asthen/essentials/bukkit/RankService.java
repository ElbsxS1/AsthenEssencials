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
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Entity;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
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
            // the vanilla /gamemode also changes OTHER players, so only owners get it; ranks switch mode with /modo or the rod
            if (owner) att.setPermission("minecraft.command.gamemode", true);
            for (String node : rank.extraPerms()) att.setPermission(node, true);
            if (owner) att.setPermission(OWNER_PERMISSION, true);
            attachments.put(id, att);
        }
        if (!p.hasPermission(AdminItem.PERMISSION)) {
            plugin.adminItem().purge(p); // lost the panel power: the rod goes too
        } else if (powers.contains(Powers.KEEP_ROD) && !plugin.adminItem().has(p) && !plugin.adminItem().give(p)) {
            Msg.err(p, "Esvazie um espaço no inventário: sua vara do Painel Admin não coube.");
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
        plugin.tags().refreshAll(); // the new tag shows at once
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

    // ------------------------------------------------------------------ safety powers
    private boolean noItems(Player p) {
        return has(p, Powers.NO_ITEMS);
    }

    /** Invulnerable: no damage of any kind. Falling into the void sends the player back to the world spawn. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !has(p, Powers.INVULNERABLE)) return;
        e.setCancelled(true);
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID && p.getLocation().getY() < p.getWorld().getMinHeight()) {
            p.setFallDistance(0);
            p.teleportAsync(p.getWorld().getSpawnLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && has(p, Powers.INVULNERABLE) && e.getFoodLevel() < p.getFoodLevel()) e.setCancelled(true);
    }

    /** Last line of defence (a plugin that sets the health to 0): nothing is dropped and nothing is lost. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        if (has(p, Powers.INVULNERABLE) || noItems(p)) {
            e.setKeepInventory(true);
            e.setKeepLevel(true);
            e.setDroppedExp(0);
            e.getDrops().clear();
        } else if (has(p, Powers.KEEP_ROD)) {
            e.getDrops().removeIf(plugin.adminItem()::is);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> apply(p)); // gives the rod back if it was lost
    }

    /** No items: nothing can be dropped, so nothing can be given away. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (noItems(p)) {
            e.setCancelled(true);
            Msg.err(p, "Seu cargo não pode dropar itens.");
        } else if (has(p, Powers.KEEP_ROD) && plugin.adminItem().is(e.getItemDrop().getItemStack())) {
            e.setCancelled(true);
            Msg.err(p, "A vara do Painel Admin não pode ser largada.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && noItems(p)) e.setCancelled(true);
    }

    /** No items: no chests, ender chest, barrels, hoppers, villagers, horses or other people's containers. Plugin menus are not affected. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player p) || !noItems(p)) return;
        Inventory inv = e.getInventory();
        InventoryHolder holder = inv.getHolder();
        boolean foreign = inv.getType() == InventoryType.ENDER_CHEST
                || holder instanceof BlockState || holder instanceof DoubleChest
                || (holder instanceof Entity && !(holder instanceof Player));
        if (foreign) {
            e.setCancelled(true);
            Msg.err(p, "Seu cargo não pode abrir baús, ender chest nem comércio.");
        }
    }

    /** Fixed rod: it stays in the player's own inventory (no chest, crafting grid, item frame or drop). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !has(p, Powers.KEEP_ROD)) return;
        AdminItem rod = plugin.adminItem();
        boolean involved = rod.is(e.getCurrentItem()) || rod.is(e.getCursor())
                || (e.getHotbarButton() >= 0 && rod.is(p.getInventory().getItem(e.getHotbarButton())))
                || (e.getClick() == ClickType.SWAP_OFFHAND && rod.is(p.getInventory().getItemInOffHand()));
        if (!involved) return;
        Inventory clicked = e.getClickedInventory();
        boolean otherOpen = e.getView().getTopInventory().getType() != InventoryType.CRAFTING;
        if ((clicked != null && !clicked.equals(p.getInventory()))
                || (e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY && otherOpen)
                || e.getClick() == ClickType.DROP || e.getClick() == ClickType.CONTROL_DROP
                || e.getSlotType() == InventoryType.SlotType.OUTSIDE) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !has(p, Powers.KEEP_ROD)) return;
        AdminItem rod = plugin.adminItem();
        boolean involved = rod.is(e.getOldCursor());
        for (var it : e.getNewItems().values()) involved |= rod.is(it);
        if (!involved) return;
        int top = e.getView().getTopInventory().getSize();
        for (int raw : e.getRawSlots()) {
            if (raw < top) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (!has(p, Powers.KEEP_ROD)) return;
        var inv = p.getInventory();
        if (plugin.adminItem().is(inv.getItemInMainHand()) || plugin.adminItem().is(inv.getItemInOffHand())) e.setCancelled(true); // item frames, armor stands
    }

    // ------------------------------------------------------------------ switching mode (no command needed: rod or panel)
    /** Game modes this player can switch between: the rank's modes, or survival and spectator for admins without a rank. */
    List<String> modesFor(Player p) {
        Set<String> allowed = ranks().allowedModes(p.getUniqueId());
        List<String> out = new ArrayList<>();
        for (String m : Ranks.MODES) {
            if (allowed == null ? (m.equals("survival") || m.equals("spectator")) : allowed.contains(m)) out.add(m);
        }
        return out;
    }

    boolean canSwitchMode(Player p) {
        if (p.hasPermission(AdminItem.PERMISSION)) return true;
        Rank r = ranks().rankOf(p.getUniqueId());
        return r != null && !r.gamemodes().isEmpty();
    }

    /** Next game mode of the player's list (survival <-> spectator for the ready-made adm). Works with the rod, the panel or /modo. */
    void switchMode(Player p) {
        if (!canSwitchMode(p)) {
            Msg.err(p, "Você não pode trocar de modo de jogo.");
            return;
        }
        List<String> modes = modesFor(p);
        if (modes.size() < 2) {
            Msg.err(p, "Seu cargo só tem um modo de jogo.");
            return;
        }
        String next = modes.get((modes.indexOf(p.getGameMode().name().toLowerCase(Locale.ROOT)) + 1) % modes.size());
        GameMode gm = GameMode.valueOf(next.toUpperCase(Locale.ROOT));
        boolean fromSpectator = p.getGameMode() == GameMode.SPECTATOR;
        p.setGameMode(gm);
        if (fromSpectator && (gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE)) unstick(p);
        Msg.ok(p, "Modo de jogo: " + OwnerMenu.modeName(next) + ".");
    }

    /** Leaving spectator inside a wall would suffocate: put the player on top of the ground there. */
    private void unstick(Player p) {
        Location l = p.getLocation();
        World w = l.getWorld();
        if (w == null || w.getEnvironment() != World.Environment.NORMAL) return;
        if (l.getBlock().isPassable() && l.clone().add(0, 1, 0).getBlock().isPassable()) return;
        int y = w.getHighestBlockYAt(l);
        p.teleportAsync(new Location(w, l.getX(), y + 1, l.getZ(), l.getYaw(), l.getPitch()));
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
            case IS_OWNER -> "Esse jogador é dono e sempre mostra a tag de dono. Para dar outro cargo, remova-o dos donos antes.";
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
