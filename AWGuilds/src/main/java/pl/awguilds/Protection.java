package pl.awguilds;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

public final class Protection {
    private final AWGuilds plugin;

    public Protection(AWGuilds plugin) {
        this.plugin = plugin;
    }

    public boolean isSpawn(Location l) {
        World main = plugin.mainWorld();
        if (l.getWorld() == null || !l.getWorld().equals(main)) return false;
        Location s = main.getSpawnLocation();
        int r = plugin.getConfig().getInt("spawn.radius", 40);
        return Math.abs(l.getBlockX() - s.getBlockX()) <= r && Math.abs(l.getBlockZ() - s.getBlockZ()) <= r;
    }

    /** Czy gracz może budować/niszczyć/używać bloków w tym miejscu. */
    public boolean canModify(Player p, Location l, boolean notify) {
        if (plugin.isBypass(p)) return true;
        if (isSpawn(l)) {
            if (notify) Msg.send(p, "&cNa spawnie nie można budować ani niszczyć.");
            return false;
        }
        Guild owner = plugin.guilds().guildAt(l);
        if (owner == null) return true;
        Guild mine = plugin.guilds().byPlayer(p.getUniqueId());
        if (mine == owner) return true;
        if (mine != null && plugin.wars().atWar(mine, owner)) return true;
        if (notify) Msg.send(p, "&cTen teren należy do gildii &6[" + owner.getTag() + "]&c.");
        return false;
    }

    /** Czy wybuch może zniszczyć blok w tym miejscu. */
    public boolean explosionAllowed(Location l) {
        if (isSpawn(l)) return false;
        Guild owner = plugin.guilds().guildAt(l);
        if (owner == null) return true;
        return plugin.wars().activeWar(owner) != null;
    }
}
