package pl.awguilds;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class TeleportManager {
    private final AWGuilds plugin;
    private final Set<UUID> pending = new HashSet<>();

    public TeleportManager(AWGuilds plugin) {
        this.plugin = plugin;
    }

    public void teleport(Player p, Location dest) {
        int delay = plugin.getConfig().getInt("teleport.warmup-seconds", 3);
        if (delay <= 0 || plugin.isBypass(p)) {
            p.teleport(dest);
            return;
        }
        if (!pending.add(p.getUniqueId())) {
            Msg.send(p, "&cTeleportacja już trwa.");
            return;
        }
        final Location start = p.getLocation().clone();
        Msg.send(p, "&eTeleportacja za " + delay + " s. Nie ruszaj się!");
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pending.remove(p.getUniqueId());
            if (!p.isOnline()) return;
            if (!p.getWorld().equals(start.getWorld()) || p.getLocation().distanceSquared(start) > 1.5) {
                Msg.send(p, "&cTeleportacja anulowana (ruszyłeś się).");
                return;
            }
            p.teleport(dest);
        }, delay * 20L);
    }
}
