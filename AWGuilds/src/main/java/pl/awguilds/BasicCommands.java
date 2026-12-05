package pl.awguilds;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class BasicCommands implements CommandExecutor {
    private record Tpa(UUID from, long expires) {}

    private record Home(String world, double x, double y, double z, float yaw, float pitch) {}

    private final AWGuilds plugin;
    private final Map<UUID, Tpa> requests = new HashMap<>(); // klucz = odbiorca

    public BasicCommands(AWGuilds plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Tylko dla graczy.");
            return true;
        }
        switch (cmd.getName().toLowerCase()) {
            case "spawn" -> spawn(p);
            case "sethome" -> setHome(p);
            case "home" -> home(p);
            case "tpa" -> tpa(p, args);
            case "tpaccept" -> tpAccept(p);
            case "tpdeny" -> tpDeny(p);
            default -> { }
        }
        return true;
    }

    private void spawn(Player p) {
        World w = plugin.mainWorld();
        Location s = w.getSpawnLocation().clone().add(0.5, 0, 0.5);
        plugin.teleports().teleport(p, s);
    }

    private void setHome(Player p) {
        Location l = p.getLocation();
        if (!plugin.protection().canModify(p, l, false)) {
            Msg.send(p, "&cNie możesz ustawić domu na spawnie ani na cudzym terenie gildii.");
            return;
        }
        plugin.db().update("INSERT OR REPLACE INTO homes(uuid,world,x,y,z,yaw,pitch) VALUES(?,?,?,?,?,?,?)",
                p.getUniqueId().toString(), l.getWorld().getName(), l.getX(), l.getY(), l.getZ(),
                (double) l.getYaw(), (double) l.getPitch());
        Msg.send(p, "&aDom ustawiony.");
    }

    private void home(Player p) {
        List<Home> list = plugin.db().query("SELECT world,x,y,z,yaw,pitch FROM homes WHERE uuid=?",
                rs -> new Home(rs.getString(1), rs.getDouble(2), rs.getDouble(3), rs.getDouble(4),
                        (float) rs.getDouble(5), (float) rs.getDouble(6)),
                p.getUniqueId().toString());
        if (list.isEmpty()) {
            Msg.send(p, "&cNie masz ustawionego domu. Użyj &e/sethome&c.");
            return;
        }
        Home h = list.get(0);
        World w = Bukkit.getWorld(h.world());
        if (w == null) {
            Msg.send(p, "&cŚwiat domu nie istnieje.");
            return;
        }
        plugin.teleports().teleport(p, new Location(w, h.x(), h.y(), h.z(), h.yaw(), h.pitch()));
    }

    private void tpa(Player p, String[] args) {
        if (args.length < 1) {
            Msg.send(p, "&cUżycie: /tpa <gracz>");
            return;
        }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null || t.equals(p)) {
            Msg.send(p, "&cNie znaleziono takiego gracza online.");
            return;
        }
        long ttl = plugin.getConfig().getLong("teleport.tpa-expire-seconds", 60) * 1000L;
        requests.put(t.getUniqueId(), new Tpa(p.getUniqueId(), System.currentTimeMillis() + ttl));
        Msg.send(p, "&aWysłano prośbę o teleportację do &f" + t.getName() + "&a.");
        Msg.send(t, "&f" + p.getName() + " &7chce się do Ciebie teleportować. &a/tpaccept &7lub &c/tpdeny");
    }

    private void tpAccept(Player p) {
        Tpa r = requests.remove(p.getUniqueId());
        if (r == null || r.expires() < System.currentTimeMillis()) {
            Msg.send(p, "&cBrak aktywnej prośby o teleportację.");
            return;
        }
        Player from = Bukkit.getPlayer(r.from());
        if (from == null) {
            Msg.send(p, "&cGracz jest już offline.");
            return;
        }
        Msg.send(p, "&aZaakceptowano prośbę gracza &f" + from.getName() + "&a.");
        plugin.teleports().teleport(from, p.getLocation());
    }

    private void tpDeny(Player p) {
        Tpa r = requests.remove(p.getUniqueId());
        if (r == null) {
            Msg.send(p, "&cBrak aktywnej prośby o teleportację.");
            return;
        }
        Player from = Bukkit.getPlayer(r.from());
        if (from != null) Msg.send(from, "&c" + p.getName() + " odrzucił Twoją prośbę o teleportację.");
        Msg.send(p, "&eOdrzucono prośbę.");
    }
}
