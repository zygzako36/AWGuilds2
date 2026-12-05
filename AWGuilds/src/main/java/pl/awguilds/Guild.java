package pl.awguilds;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class Guild {
    public static final int BASE_HALF = 7; // 15x15
    public static final int STEP = 4;      // +4 bloki w każdą stronę

    public static final class Member {
        public String name;
        public Rank rank;

        public Member(String name, Rank rank) {
            this.name = name;
            this.rank = rank;
        }
    }

    private final int id;
    private final String name;
    private final String tag;
    private UUID leader;
    private String world;
    private int hx, hy, hz;
    private int level;
    private int slots;
    private double hp;
    private long lastRegen;
    private long lastMove;
    private boolean dirty;
    private final Map<UUID, Member> members = new LinkedHashMap<>();

    public Guild(int id, String name, String tag, UUID leader, String world, int hx, int hy, int hz) {
        this.id = id;
        this.name = name;
        this.tag = tag;
        this.leader = leader;
        this.world = world;
        this.hx = hx;
        this.hy = hy;
        this.hz = hz;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getTag() { return tag; }
    public UUID getLeader() { return leader; }
    public void setLeader(UUID leader) { this.leader = leader; }
    public String getWorld() { return world; }
    public int getHx() { return hx; }
    public int getHy() { return hy; }
    public int getHz() { return hz; }

    public void setHeart(String world, int x, int y, int z) {
        this.world = world;
        this.hx = x;
        this.hy = y;
        this.hz = z;
    }

    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = level; }
    public int getSlots() { return slots; }
    public void setSlots(int slots) { this.slots = slots; }
    public double getHp() { return hp; }
    public void setHp(double hp) { this.hp = hp; }
    public long getLastRegen() { return lastRegen; }
    public void setLastRegen(long v) { this.lastRegen = v; }
    public long getLastMove() { return lastMove; }
    public void setLastMove(long v) { this.lastMove = v; }

    public void markDirty() { dirty = true; }
    public boolean isDirty() { return dirty; }
    public void clearDirty() { dirty = false; }

    public Map<UUID, Member> members() { return members; }
    public int size() { return members.size(); }

    public Rank rankOf(UUID u) {
        Member m = members.get(u);
        return m == null ? null : m.rank;
    }

    public Map.Entry<UUID, Member> findMember(String playerName) {
        for (Map.Entry<UUID, Member> e : members.entrySet()) {
            if (e.getValue().name.equalsIgnoreCase(playerName)) {
                return e;
            }
        }
        return null;
    }

    public int half() { return BASE_HALF + STEP * level; }
    public int sideLength() { return half() * 2 + 1; }

    public boolean contains(String worldName, int x, int z) {
        if (!world.equals(worldName)) return false;
        int h = half();
        return Math.abs(x - hx) <= h && Math.abs(z - hz) <= h;
    }

    public Location heartLocation() {
        World w = Bukkit.getWorld(world);
        if (w == null) return null;
        return new Location(w, hx + 0.5, hy, hz + 0.5);
    }
}
