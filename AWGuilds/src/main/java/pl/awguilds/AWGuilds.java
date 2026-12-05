package pl.awguilds;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class AWGuilds extends JavaPlugin {
    private Database database;
    private GuildManager guilds;
    private WarManager wars;
    private HeartManager hearts;
    private Protection protection;
    private Items items;
    private TeleportManager teleports;
    private final Set<UUID> bypass = ConcurrentHashMap.newKeySet();

    @Override
    public void onEnable() {
        saveDefaultConfig();

        database = new Database(this);
        try {
            database.open();
        } catch (Exception e) {
            getLogger().severe("Nie można otworzyć bazy SQLite: " + e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        items = new Items(this);
        protection = new Protection(this);
        teleports = new TeleportManager(this);
        hearts = new HeartManager(this);
        guilds = new GuildManager(this, database);
        wars = new WarManager(this);
        guilds.load();
        wars.load();

        int needed = 2 * (Guild.BASE_HALF + Guild.STEP * getConfig().getInt("guild.max-territory-level", 10)) + 1;
        if (getConfig().getInt("guild.min-heart-distance", 110) < needed) {
            getLogger().warning("guild.min-heart-distance jest mniejsze niż maksymalny rozmiar terenu (" + needed
                    + "). Claimy mogą się nakładać!");
        }

        Bukkit.getPluginManager().registerEvents(new ProtectionListener(this), this);
        Bukkit.getPluginManager().registerEvents(new HeartListener(this), this);
        Bukkit.getPluginManager().registerEvents(new PlayerListener(this), this);

        GuildCommand gc = new GuildCommand(this);
        getCommand("g").setExecutor(gc);
        getCommand("g").setTabCompleter(gc);
        BasicCommands basic = new BasicCommands(this);
        for (String name : new String[]{"spawn", "home", "sethome", "tpa", "tpaccept", "tpdeny"}) {
            getCommand(name).setExecutor(basic);
        }
        getCommand("awg").setExecutor(new AdminCommand(this));

        applyBorder();

        Bukkit.getScheduler().runTaskLater(this, () -> hearts.ensureAll(true), 40L);
        Bukkit.getScheduler().runTaskTimer(this, () -> wars.tick(), 200L, 200L);
        Bukkit.getScheduler().runTaskTimer(this, () -> hearts.regenTick(), 400L, 400L);
        Bukkit.getScheduler().runTaskTimer(this, () -> hearts.ensureAll(false), 600L, 600L);
        Bukkit.getScheduler().runTaskTimer(this, () -> guilds.saveDirty(), 600L, 600L);

        getLogger().info("AW Guilds włączony.");
    }

    @Override
    public void onDisable() {
        if (guilds != null) guilds.saveAll();
        if (database != null) database.close();
    }

    public void applyBorder() {
        int size = getConfig().getInt("world.border-size", 5000);
        if (size <= 0) return;
        World w = mainWorld();
        w.getWorldBorder().setCenter(w.getSpawnLocation().getX(), w.getSpawnLocation().getZ());
        w.getWorldBorder().setSize(size);
    }

    public World mainWorld() {
        return Bukkit.getWorlds().get(0);
    }

    public boolean isBypass(Player p) {
        return bypass.contains(p.getUniqueId());
    }

    public boolean toggleBypass(Player p) {
        if (!bypass.add(p.getUniqueId())) {
            bypass.remove(p.getUniqueId());
            return false;
        }
        return true;
    }

    public Database db() { return database; }
    public GuildManager guilds() { return guilds; }
    public WarManager wars() { return wars; }
    public HeartManager hearts() { return hearts; }
    public Protection protection() { return protection; }
    public Items items() { return items; }
    public TeleportManager teleports() { return teleports; }
}
