package pl.awguilds;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class HeartManager {
    private final AWGuilds plugin;
    private final NamespacedKey key;
    private final Map<Integer, UUID> crystalIds = new HashMap<>();

    public HeartManager(AWGuilds plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "heart_guild");
    }

    public NamespacedKey key() {
        return key;
    }

    public double maxHp() {
        return plugin.getConfig().getDouble("heart.max-hp", 1000);
    }

    /** ID gildii, jeśli encja jest sercem gildii; w przeciwnym razie null. */
    public Integer guildIdOf(Entity e) {
        if (!(e instanceof EnderCrystal)) return null;
        return e.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
    }

    public boolean isAt(EnderCrystal c, Guild g) {
        Location hl = g.heartLocation();
        if (hl == null || c.getWorld() != hl.getWorld()) return false;
        return c.getLocation().distanceSquared(hl) < 9;
    }

    public EnderCrystal find(Guild g) {
        UUID id = crystalIds.get(g.getId());
        if (id != null) {
            Entity e = Bukkit.getEntity(id);
            if (e instanceof EnderCrystal c && c.isValid()) return c;
        }
        World w = Bukkit.getWorld(g.getWorld());
        if (w == null || !w.isChunkLoaded(g.getHx() >> 4, g.getHz() >> 4)) return null;
        for (Entity e : w.getNearbyEntities(g.heartLocation(), 3, 3, 3)) {
            if (e instanceof EnderCrystal c) {
                Integer gid = guildIdOf(c);
                if (gid != null && gid == g.getId()) {
                    crystalIds.put(g.getId(), c.getUniqueId());
                    return c;
                }
            }
        }
        return null;
    }

    /** Upewnia się, że w załadowanym chunku jest dokładnie jeden kryształ serca. */
    public void ensure(Guild g) {
        World w = Bukkit.getWorld(g.getWorld());
        if (w == null || !w.isChunkLoaded(g.getHx() >> 4, g.getHz() >> 4)) return;
        List<EnderCrystal> found = new ArrayList<>();
        for (Entity e : w.getNearbyEntities(g.heartLocation(), 3, 3, 3)) {
            if (e instanceof EnderCrystal c) {
                Integer gid = guildIdOf(c);
                if (gid != null && gid == g.getId()) found.add(c);
            }
        }
        EnderCrystal keep;
        if (found.isEmpty()) {
            keep = w.spawn(g.heartLocation(), EnderCrystal.class);
            keep.setShowingBottom(false);
            keep.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, g.getId());
            keep.setCustomNameVisible(true);
        } else {
            keep = found.get(0);
            for (int i = 1; i < found.size(); i++) {
                found.get(i).remove();
            }
        }
        crystalIds.put(g.getId(), keep.getUniqueId());
        updateName(g, keep);
    }

    public void ensureAll(boolean loadChunks) {
        for (Guild g : plugin.guilds().all()) {
            if (loadChunks) {
                World w = Bukkit.getWorld(g.getWorld());
                if (w != null) w.getChunkAt(g.getHx() >> 4, g.getHz() >> 4);
            }
            ensure(g);
        }
    }

    public void remove(Guild g) {
        EnderCrystal c = find(g);
        if (c != null) c.remove();
        crystalIds.remove(g.getId());
    }

    public void updateName(Guild g) {
        EnderCrystal c = find(g);
        if (c != null) updateName(g, c);
    }

    private void updateName(Guild g, EnderCrystal c) {
        c.setCustomName(Msg.c("&c❤ &f" + (int) Math.ceil(g.getHp()) + "&7/&f" + (int) maxHp()
                + " &8| &6[" + g.getTag() + "]"));
        c.setCustomNameVisible(true);
    }

    public void damage(Guild g, double amount) {
        if (amount <= 0) return;
        g.setHp(Math.max(0, g.getHp() - amount));
        g.markDirty();
        updateName(g);
        if (g.getHp() <= 0) {
            plugin.wars().heartDestroyed(g);
        }
    }

    public void heal(Guild g, double amount) {
        g.setHp(Math.min(maxHp(), g.getHp() + amount));
        g.markDirty();
        updateName(g);
    }

    public void regenTick() {
        long now = System.currentTimeMillis();
        long interval = Math.max(1, plugin.getConfig().getLong("heart.regen-interval-seconds", 300)) * 1000L;
        double amount = plugin.getConfig().getDouble("heart.regen-hp", 1);
        for (Guild g : plugin.guilds().all()) {
            if (plugin.wars().activeWar(g) != null || g.getHp() >= maxHp()) {
                g.setLastRegen(now);
                continue;
            }
            long steps = (now - g.getLastRegen()) / interval;
            if (steps <= 0) continue;
            g.setHp(Math.min(maxHp(), g.getHp() + steps * amount));
            g.setLastRegen(g.getLastRegen() + steps * interval);
            g.markDirty();
            updateName(g);
        }
    }
}
