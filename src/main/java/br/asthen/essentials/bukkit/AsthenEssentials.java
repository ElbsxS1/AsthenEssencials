package br.asthen.essentials.bukkit;

import br.asthen.essentials.core.Clans;
import br.asthen.essentials.core.Cooldowns;
import br.asthen.essentials.core.Pickups;
import br.asthen.essentials.core.Places;
import br.asthen.essentials.core.PlayerSettings;
import br.asthen.essentials.core.Punishments;
import br.asthen.essentials.core.Reports;
import br.asthen.essentials.core.TpaManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import br.asthen.essentials.core.Powers;
import br.asthen.essentials.core.Ranks;
import java.nio.file.Path;

public final class AsthenEssentials extends JavaPlugin {

    private static final String[] COMMANDS = {"menu", "bussola", "adminitem", "painel", "sethome", "home", "delhome", "homes",
            "tpa", "tpaccept", "tpdeny", "kick", "ban", "tempban", "unban",
            "mute", "unmute", "aessentials", "denunciar", "clan", "dono", "modo"};

    private Places places;
    private Pickups pickups;
    private Punishments punishments;
    private PlayerSettings settings;
    private TpaManager tpa;
    private final Cooldowns cooldowns = new Cooldowns();
    private Teleporter teleporter;
    private MenuService menus;
    private MenuItem menuItem;
    private AdminItem adminItem;
    private AdminMenu adminMenu;
    private Prompts prompts;
    private Reports reports;
    private Clans clans;
    private ClanService clanService;
    private Ranks ranks;
    private NameTags tags;
    private RankService rankService;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Path data = getDataFolder().toPath();
        places = new Places(data.resolve("places.json"));
        pickups = new Pickups(data.resolve("pickups.json"));
        punishments = new Punishments(data.resolve("punishments.json"));
        settings = new PlayerSettings(data.resolve("settings.json"));
        tpa = new TpaManager(Math.max(5, getConfig().getInt("teleport.tpa-timeout-seconds", 60)));
        teleporter = new Teleporter(this, cooldowns);
        menus = new MenuService(this);
        menuItem = new MenuItem(this);
        adminItem = new AdminItem(this);
        adminMenu = new AdminMenu(this);
        prompts = new Prompts(this);
        reports = new Reports(data.resolve("reports.log"));
        clans = new Clans(data.resolve("clans.json"));
        clanService = new ClanService(this);
        ranks = new Ranks(data.resolve("ranks.json"));
        rankService = new RankService(this);

        Commands handler = new Commands(this);
        for (String name : COMMANDS) {
            PluginCommand c = getCommand(name);
            if (c != null) {
                c.setExecutor(handler);
                c.setTabCompleter(handler);
            }
        }
        // Prompts first: it must see a chat line before the mute check does
        getServer().getPluginManager().registerEvents(prompts, this);
        getServer().getPluginManager().registerEvents(new Events(this), this);
        getServer().getPluginManager().registerEvents(new MenuListener(this), this);
        getServer().getPluginManager().registerEvents(new MenuItemListener(this, menuItem), this);
        getServer().getPluginManager().registerEvents(new AdminItemListener(this, adminItem), this);
        getServer().getPluginManager().registerEvents(new ItemGuard(menuItem, adminItem), this);
        getServer().getPluginManager().registerEvents(rankService, this);
        for (Player online : Bukkit.getOnlinePlayers()) rankService.apply(online); // after a /reload
        tags = new NameTags(this);
        getServer().getPluginManager().registerEvents(tags, this);
        tags.start();
        boolean floodgate = Bukkit.getPluginManager().getPlugin("floodgate") != null;
        getLogger().info("AsthenEssentials ativo. Menu Bedrock (Floodgate): " + (floodgate ? "sim" : "não, usando baú para todos"));
    }

    @Override
    public void onDisable() {
        if (tags != null) tags.clearNameplates();
    }

    void reload() {
        reloadConfig();
    }

    Pickups pickups() {
        return pickups;
    }

    /** Menu, homes and /tpa only work in these worlds (config worlds.allowed, default: survival). */
    boolean inAllowedWorld(Player p) {
        if (rankService.has(p, Powers.ANY_WORLD)) return true;
        for (String w : getConfig().getStringList("worlds.allowed")) {
            if (w.equalsIgnoreCase(p.getWorld().getName())) return true;
        }
        return false;
    }

    /** Like inAllowedWorld, but tells the player why not. */
    boolean requireAllowedWorld(Player p) {
        if (inAllowedWorld(p)) return true;
        Msg.err(p, "Isso só funciona na sobrevivência.");
        return false;
    }

    Places places() {
        return places;
    }

    PlayerSettings settings() {
        return settings;
    }

    Punishments punishments() {
        return punishments;
    }

    TpaManager tpa() {
        return tpa;
    }

    Teleporter teleporter() {
        return teleporter;
    }

    Cooldowns cooldowns() {
        return cooldowns;
    }

    MenuItem menuItem() {
        return menuItem;
    }

    MenuService menus() {
        return menus;
    }

    AdminItem adminItem() {
        return adminItem;
    }

    AdminMenu adminMenu() {
        return adminMenu;
    }

    Prompts prompts() {
        return prompts;
    }

    Reports reports() {
        return reports;
    }

    Clans clans() {
        return clans;
    }

    NameTags tags() {
        return tags;
    }

    Ranks ranks() {
        return ranks;
    }

    RankService rankService() {
        return rankService;
    }

    ClanService clanService() {
        return clanService;
    }
}
