package pl.awguilds;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class GuildManager {
    public record Invite(int guildId, long expires) {}

    private final AWGuilds plugin;
    private final Database db;
    private final Map<Integer, Guild> byId = new LinkedHashMap<>();
    private final Map<UUID, Guild> byPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();

    public GuildManager(AWGuilds plugin, Database db) {
        this.plugin = plugin;
        this.db = db;
    }

    // ---------- ładowanie / zapis ----------

    public void load() {
        List<Guild> list = db.query(
                "SELECT id,name,tag,leader,world,hx,hy,hz,level,slots,hp,last_regen,last_move FROM guilds",
                rs -> {
                    Guild g = new Guild(rs.getInt(1), rs.getString(2), rs.getString(3),
                            UUID.fromString(rs.getString(4)), rs.getString(5),
                            rs.getInt(6), rs.getInt(7), rs.getInt(8));
                    g.setLevel(rs.getInt(9));
                    g.setSlots(rs.getInt(10));
                    g.setHp(rs.getDouble(11));
                    g.setLastRegen(rs.getLong(12));
                    g.setLastMove(rs.getLong(13));
                    return g;
                });
        for (Guild g : list) {
            byId.put(g.getId(), g);
        }
        record Row(String uuid, int guildId, String name, String rank) {}
        List<Row> rows = db.query("SELECT uuid,guild_id,name,rank FROM members",
                rs -> new Row(rs.getString(1), rs.getInt(2), rs.getString(3), rs.getString(4)));
        for (Row r : rows) {
            Guild g = byId.get(r.guildId());
            if (g == null) continue;
            UUID u = UUID.fromString(r.uuid());
            Rank rank;
            try {
                rank = Rank.valueOf(r.rank());
            } catch (IllegalArgumentException e) {
                rank = Rank.MEMBER;
            }
            g.members().put(u, new Guild.Member(r.name(), rank));
            byPlayer.put(u, g);
        }
        plugin.getLogger().info("Wczytano gildii: " + byId.size());
    }

    public void save(Guild g) {
        db.update("UPDATE guilds SET leader=?, world=?, hx=?, hy=?, hz=?, level=?, slots=?, hp=?, last_regen=?, last_move=? WHERE id=?",
                g.getLeader().toString(), g.getWorld(), g.getHx(), g.getHy(), g.getHz(),
                g.getLevel(), g.getSlots(), g.getHp(), g.getLastRegen(), g.getLastMove(), g.getId());
        g.clearDirty();
    }

    public void saveDirty() {
        for (Guild g : all()) {
            if (g.isDirty()) save(g);
        }
    }

    public void saveAll() {
        for (Guild g : all()) save(g);
    }

    // ---------- dostęp ----------

    public Collection<Guild> all() {
        return new ArrayList<>(byId.values());
    }

    public Guild byId(int id) {
        return byId.get(id);
    }

    public Guild byPlayer(UUID u) {
        return byPlayer.get(u);
    }

    public Guild byTag(String tag) {
        for (Guild g : byId.values()) {
            if (g.getTag().equalsIgnoreCase(tag)) return g;
        }
        return null;
    }

    public Guild byName(String name) {
        for (Guild g : byId.values()) {
            if (g.getName().equalsIgnoreCase(name)) return g;
        }
        return null;
    }

    public Guild guildAt(World w, int x, int z) {
        if (w == null) return null;
        String wn = w.getName();
        for (Guild g : byId.values()) {
            if (g.contains(wn, x, z)) return g;
        }
        return null;
    }

    public Guild guildAt(Location l) {
        return guildAt(l.getWorld(), l.getBlockX(), l.getBlockZ());
    }

    public Guild guildAt(Block b) {
        return guildAt(b.getWorld(), b.getX(), b.getZ());
    }

    // ---------- operacje ----------

    /** Zwraca komunikat błędu albo null, jeśli w tym miejscu można postawić serce. */
    public String checkSite(Location loc, Guild ignore) {
        World w = loc.getWorld();
        World main = plugin.mainWorld();
        if (w == null || !w.equals(main)) {
            return "Serce można postawić tylko w głównym świecie (" + main.getName() + ").";
        }
        Location s = main.getSpawnLocation();
        int bx = loc.getBlockX();
        int bz = loc.getBlockZ();
        int minSpawn = plugin.getConfig().getInt("guild.min-spawn-distance", 100);
        if (Math.max(Math.abs(bx - s.getBlockX()), Math.abs(bz - s.getBlockZ())) < minSpawn) {
            return "Za blisko spawnu (min. " + minSpawn + " bloków).";
        }
        int minHeart = plugin.getConfig().getInt("guild.min-heart-distance", 110);
        for (Guild g : byId.values()) {
            if (g == ignore || !g.getWorld().equals(w.getName())) continue;
            int d = Math.max(Math.abs(g.getHx() - bx), Math.abs(g.getHz() - bz));
            if (d < minHeart) {
                return "Za blisko serca gildii [" + g.getTag() + "] (min. " + minHeart + " bloków).";
            }
        }
        WorldBorder wb = w.getWorldBorder();
        double half = wb.getSize() / 2.0;
        int maxHalf = Guild.BASE_HALF + Guild.STEP * plugin.getConfig().getInt("guild.max-territory-level", 10);
        Location c = wb.getCenter();
        if (Math.abs(loc.getX() - c.getX()) + maxHalf > half || Math.abs(loc.getZ() - c.getZ()) + maxHalf > half) {
            return "Za blisko granicy świata.";
        }
        return null;
    }

    public Guild create(String tag, String name, Player leader, List<Player> others, Location loc) {
        long now = System.currentTimeMillis();
        double hp = plugin.getConfig().getDouble("heart.max-hp", 1000);
        int slots = plugin.getConfig().getInt("guild.start-slots", 3);
        String worldName = loc.getWorld().getName();
        long id = db.insert("INSERT INTO guilds(name,tag,leader,world,hx,hy,hz,level,slots,hp,last_regen,last_move,created) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                name, tag, leader.getUniqueId().toString(), worldName,
                loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), 0, slots, hp, now, 0L, now);
        Guild g = new Guild((int) id, name, tag, leader.getUniqueId(), worldName,
                loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        g.setSlots(slots);
        g.setHp(hp);
        g.setLastRegen(now);
        byId.put(g.getId(), g);
        addMember(g, leader.getUniqueId(), leader.getName(), Rank.LEADER);
        for (Player o : others) {
            addMember(g, o.getUniqueId(), o.getName(), Rank.MEMBER);
        }
        plugin.hearts().ensure(g);
        return g;
    }

    public void addMember(Guild g, UUID u, String name, Rank rank) {
        g.members().put(u, new Guild.Member(name, rank));
        byPlayer.put(u, g);
        db.update("INSERT OR REPLACE INTO members(uuid,guild_id,name,rank) VALUES(?,?,?,?)",
                u.toString(), g.getId(), name, rank.name());
    }

    public void removeMember(Guild g, UUID u) {
        g.members().remove(u);
        byPlayer.remove(u);
        db.update("DELETE FROM members WHERE uuid=?", u.toString());
    }

    public void setRank(Guild g, UUID u, Rank rank) {
        Guild.Member m = g.members().get(u);
        if (m == null) return;
        m.rank = rank;
        db.update("UPDATE members SET rank=? WHERE uuid=?", rank.name(), u.toString());
    }

    public void transferLeader(Guild g, UUID newLeader) {
        UUID old = g.getLeader();
        g.setLeader(newLeader);
        setRank(g, old, Rank.VICE);
        setRank(g, newLeader, Rank.LEADER);
        save(g);
    }

    public void refreshName(UUID u, String name) {
        Guild g = byPlayer.get(u);
        if (g == null) return;
        Guild.Member m = g.members().get(u);
        if (m != null && !m.name.equals(name)) {
            m.name = name;
            db.update("UPDATE members SET name=? WHERE uuid=?", name, u.toString());
        }
    }

    public void dissolve(Guild g) {
        plugin.wars().onGuildRemoved(g);
        plugin.hearts().remove(g);
        for (UUID u : new ArrayList<>(g.members().keySet())) {
            byPlayer.remove(u);
        }
        byId.remove(g.getId());
        db.update("DELETE FROM members WHERE guild_id=?", g.getId());
        db.update("DELETE FROM guilds WHERE id=?", g.getId());
    }

    // ---------- zaproszenia ----------

    public void invite(UUID target, int guildId) {
        long ttl = plugin.getConfig().getLong("guild.invite-expire-seconds", 120) * 1000L;
        invites.put(target, new Invite(guildId, System.currentTimeMillis() + ttl));
    }

    public Invite takeInvite(UUID u) {
        Invite i = invites.remove(u);
        if (i == null || i.expires() < System.currentTimeMillis()) return null;
        return i;
    }

    public static boolean validTag(String tag, int min, int max) {
        return tag.matches("[A-Za-z0-9]{" + min + "," + max + "}");
    }

    public static boolean validName(String name) {
        return name.matches("[A-Za-z0-9_]{3,16}");
    }

    public static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
