package pl.awguilds;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class GuildCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of("zaloz", "zapros", "dolacz", "opusc", "usun", "szef",
            "zastepca", "info", "lista", "teren", "ulepsz", "wojna", "wojny", "serce", "przenies", "rozwiaz", "pomoc");

    private final AWGuilds plugin;

    public GuildCommand(AWGuilds plugin) {
        this.plugin = plugin;
    }

    private GuildManager gm() {
        return plugin.guilds();
    }

    private Items items() {
        return plugin.items();
    }

    // ---------- dispatcher ----------

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Tylko dla graczy.");
            return true;
        }
        if (args.length == 0) {
            help(p);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "zaloz" -> create(p, args);
            case "zapros" -> invite(p, args);
            case "dolacz" -> join(p);
            case "opusc" -> leave(p);
            case "usun" -> kick(p, args);
            case "szef" -> transfer(p, args);
            case "zastepca" -> vice(p, args);
            case "info" -> info(p, args);
            case "lista" -> list(p);
            case "teren" -> territory(p);
            case "ulepsz" -> upgrade(p, args);
            case "wojna" -> declareWar(p, args);
            case "wojny" -> warStatus(p);
            case "serce" -> heart(p);
            case "przenies" -> moveHeart(p);
            case "rozwiaz" -> disband(p, args);
            default -> help(p);
        }
        return true;
    }

    private void help(Player p) {
        Msg.raw(p, "&6&l--- Gildie ---");
        Msg.raw(p, "&e/g zaloz <tag> <nazwa> <gracz2> <gracz3> &7- załóż gildię (współzałożyciele obok Ciebie)");
        Msg.raw(p, "&e/g zapros <gracz> &7| &e/g dolacz &7| &e/g opusc");
        Msg.raw(p, "&e/g usun <gracz> &7| &e/g szef <gracz> &7| &e/g zastepca <gracz>");
        Msg.raw(p, "&e/g info [tag] &7| &e/g lista &7| &e/g teren &7| &e/g serce");
        Msg.raw(p, "&e/g ulepsz [slot|teren] &7- rozwój gildii");
        Msg.raw(p, "&e/g wojna <tag> [GG:MM] &7- wypowiedz wojnę | &e/g wojny &7- status wojen");
        Msg.raw(p, "&e/g przenies &7- przenieś serce tam, gdzie stoisz | &e/g rozwiaz potwierdz");
    }

    // ---------- pomocnicze ----------

    private Guild mine(Player p) {
        Guild g = gm().byPlayer(p.getUniqueId());
        if (g == null) Msg.send(p, "&cNie jesteś w żadnej gildii.");
        return g;
    }

    private Guild mineManager(Player p) {
        Guild g = mine(p);
        if (g == null) return null;
        if (!g.rankOf(p.getUniqueId()).canManage()) {
            Msg.send(p, "&cWymagana ranga Wiceszefa lub Szefa.");
            return null;
        }
        return g;
    }

    private Guild mineLeader(Player p) {
        Guild g = mine(p);
        if (g == null) return null;
        if (g.rankOf(p.getUniqueId()) != Rank.LEADER) {
            Msg.send(p, "&cTylko Szef może to zrobić.");
            return null;
        }
        return g;
    }

    private void notifyGuild(Guild g, String msg) {
        for (UUID u : g.members().keySet()) {
            Player t = Bukkit.getPlayer(u);
            if (t != null) Msg.send(t, msg);
        }
    }

    // ---------- zakładanie ----------

    private void create(Player p, String[] args) {
        FileConfiguration cfg = plugin.getConfig();
        if (gm().byPlayer(p.getUniqueId()) != null) {
            Msg.send(p, "&cJesteś już w gildii.");
            return;
        }
        int minMembers = cfg.getInt("guild.min-members", 3);
        int startSlots = cfg.getInt("guild.start-slots", 3);
        if (args.length < 3 + (minMembers - 1)) {
            Msg.send(p, "&cUżycie: /g zaloz <tag> <nazwa> <gracz2> <gracz3>... &7(min. " + minMembers
                    + " osoby, wszyscy muszą stać obok Ciebie)");
            return;
        }
        String tag = args[1].toUpperCase(Locale.ROOT);
        String name = args[2];
        int minTag = cfg.getInt("guild.min-tag-length", 2);
        int maxTag = cfg.getInt("guild.max-tag-length", 5);
        if (!GuildManager.validTag(tag, minTag, maxTag)) {
            Msg.send(p, "&cTag: " + minTag + "-" + maxTag + " znaków (litery/cyfry).");
            return;
        }
        if (!GuildManager.validName(name)) {
            Msg.send(p, "&cNazwa: 3-16 znaków (litery, cyfry, _), bez spacji.");
            return;
        }
        if (gm().byTag(tag) != null || gm().byName(name) != null) {
            Msg.send(p, "&cGildia o takim tagu lub nazwie już istnieje.");
            return;
        }

        double radius = cfg.getDouble("guild.found-radius", 30);
        List<Player> others = new ArrayList<>();
        for (int i = 3; i < args.length; i++) {
            Player t = Bukkit.getPlayerExact(args[i]);
            if (t == null) {
                Msg.send(p, "&cGracz &f" + args[i] + " &cnie jest online.");
                return;
            }
            if (t.equals(p) || others.contains(t)) {
                Msg.send(p, "&cGracz &f" + t.getName() + " &cwystępuje na liście więcej niż raz.");
                return;
            }
            if (gm().byPlayer(t.getUniqueId()) != null) {
                Msg.send(p, "&cGracz &f" + t.getName() + " &cjest już w gildii.");
                return;
            }
            if (!t.getWorld().equals(p.getWorld()) || t.getLocation().distance(p.getLocation()) > radius) {
                Msg.send(p, "&cGracz &f" + t.getName() + " &cmusi stać w promieniu " + (int) radius + " bloków.");
                return;
            }
            others.add(t);
        }
        if (others.size() + 1 < minMembers) {
            Msg.send(p, "&cDo założenia gildii potrzeba minimum " + minMembers + " osób.");
            return;
        }
        if (others.size() + 1 > startSlots) {
            Msg.send(p, "&cNa start gildia może mieć maksymalnie " + startSlots + " członków.");
            return;
        }

        Location loc = p.getLocation().getBlock().getLocation();
        String siteError = gm().checkSite(loc, null);
        if (siteError != null) {
            Msg.send(p, "&c" + siteError);
            return;
        }

        Map<Material, Integer> cost = items().cost("guild.create-cost");
        if (!items().has(p, cost)) {
            Msg.send(p, "&cPotrzebujesz w ekwipunku: &f" + items().format(cost));
            return;
        }
        items().take(p, cost);

        Guild g = gm().create(tag, name, p, others, loc);
        Bukkit.broadcastMessage(Msg.c(Msg.PREFIX + "&aPowstała gildia &6[" + g.getTag() + "] " + g.getName()
                + " &a(szef: &f" + p.getName() + "&a)!"));
    }

    // ---------- członkowie ----------

    private void invite(Player p, String[] args) {
        Guild g = mineManager(p);
        if (g == null) return;
        if (args.length < 2) {
            Msg.send(p, "&cUżycie: /g zapros <gracz>");
            return;
        }
        Player t = Bukkit.getPlayerExact(args[1]);
        if (t == null) {
            Msg.send(p, "&cNie znaleziono gracza online.");
            return;
        }
        if (gm().byPlayer(t.getUniqueId()) != null) {
            Msg.send(p, "&cTen gracz jest już w gildii.");
            return;
        }
        if (g.size() >= g.getSlots()) {
            Msg.send(p, "&cBrak wolnych miejsc. Użyj &e/g ulepsz slot&c.");
            return;
        }
        gm().invite(t.getUniqueId(), g.getId());
        Msg.send(p, "&aZaproszono &f" + t.getName() + "&a.");
        Msg.send(t, "Gildia &6[" + g.getTag() + "] " + g.getName() + " &7zaprasza Cię. Wpisz &a/g dolacz");
    }

    private void join(Player p) {
        if (gm().byPlayer(p.getUniqueId()) != null) {
            Msg.send(p, "&cJesteś już w gildii.");
            return;
        }
        GuildManager.Invite inv = gm().takeInvite(p.getUniqueId());
        if (inv == null) {
            Msg.send(p, "&cNie masz aktywnego zaproszenia.");
            return;
        }
        Guild g = gm().byId(inv.guildId());
        if (g == null) {
            Msg.send(p, "&cTa gildia już nie istnieje.");
            return;
        }
        if (g.size() >= g.getSlots()) {
            Msg.send(p, "&cW tej gildii nie ma już wolnych miejsc.");
            return;
        }
        gm().addMember(g, p.getUniqueId(), p.getName(), Rank.MEMBER);
        notifyGuild(g, "&a" + p.getName() + " dołączył do gildii.");
    }

    private void leave(Player p) {
        Guild g = mine(p);
        if (g == null) return;
        if (g.rankOf(p.getUniqueId()) == Rank.LEADER) {
            Msg.send(p, "&cSzef nie może opuścić gildii. Przekaż przywództwo (&e/g szef&c) lub rozwiąż gildię (&e/g rozwiaz potwierdz&c).");
            return;
        }
        if (plugin.wars().activeWar(g) != null) {
            Msg.send(p, "&cNie możesz opuścić gildii podczas wojny.");
            return;
        }
        gm().removeMember(g, p.getUniqueId());
        Msg.send(p, "&eOpuściłeś gildię &6[" + g.getTag() + "]&e.");
        notifyGuild(g, "&e" + p.getName() + " opuścił gildię.");
    }

    private void kick(Player p, String[] args) {
        Guild g = mineManager(p);
        if (g == null) return;
        if (args.length < 2) {
            Msg.send(p, "&cUżycie: /g usun <gracz>");
            return;
        }
        Map.Entry<UUID, Guild.Member> t = g.findMember(args[1]);
        if (t == null) {
            Msg.send(p, "&cTaki gracz nie jest w Twojej gildii.");
            return;
        }
        if (t.getKey().equals(g.getLeader())) {
            Msg.send(p, "&cNie można usunąć Szefa.");
            return;
        }
        if (g.rankOf(p.getUniqueId()) == Rank.VICE && t.getValue().rank == Rank.VICE) {
            Msg.send(p, "&cWiceszef nie może usunąć innego Wiceszefa.");
            return;
        }
        String name = t.getValue().name;
        UUID id = t.getKey();
        gm().removeMember(g, id);
        Player online = Bukkit.getPlayer(id);
        if (online != null) Msg.send(online, "&cZostałeś usunięty z gildii &6[" + g.getTag() + "]&c.");
        notifyGuild(g, "&e" + name + " został usunięty z gildii.");
    }

    private void transfer(Player p, String[] args) {
        Guild g = mineLeader(p);
        if (g == null) return;
        if (args.length < 2) {
            Msg.send(p, "&cUżycie: /g szef <gracz>");
            return;
        }
        Map.Entry<UUID, Guild.Member> t = g.findMember(args[1]);
        if (t == null || t.getKey().equals(p.getUniqueId())) {
            Msg.send(p, "&cWskaż innego członka swojej gildii.");
            return;
        }
        gm().transferLeader(g, t.getKey());
        notifyGuild(g, "&6" + t.getValue().name + " &ejest teraz Szefem gildii.");
    }

    private void vice(Player p, String[] args) {
        Guild g = mineLeader(p);
        if (g == null) return;
        if (args.length < 2) {
            Msg.send(p, "&cUżycie: /g zastepca <gracz>");
            return;
        }
        Map.Entry<UUID, Guild.Member> t = g.findMember(args[1]);
        if (t == null || t.getKey().equals(g.getLeader())) {
            Msg.send(p, "&cWskaż członka gildii (innego niż Szef).");
            return;
        }
        if (t.getValue().rank == Rank.VICE) {
            gm().setRank(g, t.getKey(), Rank.MEMBER);
            notifyGuild(g, "&e" + t.getValue().name + " nie jest już Wiceszefem.");
        } else {
            gm().setRank(g, t.getKey(), Rank.VICE);
            notifyGuild(g, "&a" + t.getValue().name + " został Wiceszefem.");
        }
    }

    // ---------- informacje ----------

    private void info(Player p, String[] args) {
        Guild g;
        if (args.length >= 2) {
            g = gm().byTag(args[1]);
            if (g == null) {
                Msg.send(p, "&cNie ma gildii o tagu " + args[1] + ".");
                return;
            }
        } else {
            g = mine(p);
            if (g == null) return;
        }
        Msg.raw(p, "&6&l[" + g.getTag() + "] " + g.getName());
        StringBuilder sb = new StringBuilder();
        for (Guild.Member m : g.members().values()) {
            if (sb.length() > 0) sb.append("&7, ");
            sb.append(m.rank == Rank.LEADER ? "&c" : m.rank == Rank.VICE ? "&e" : "&f").append(m.name);
        }
        Msg.raw(p, "&7Członkowie (" + g.size() + "/" + g.getSlots() + "): " + sb);
        Msg.raw(p, "&7Teren: &f" + g.sideLength() + "x" + g.sideLength() + " &7(poziom " + g.getLevel() + "/"
                + plugin.getConfig().getInt("guild.max-territory-level", 10) + ")");
        Msg.raw(p, "&7Serce: &c" + (int) Math.ceil(g.getHp()) + "&7/&f" + (int) plugin.hearts().maxHp() + " HP");
    }

    private void list(Player p) {
        if (gm().all().isEmpty()) {
            Msg.send(p, "Nie ma jeszcze żadnych gildii.");
            return;
        }
        Msg.raw(p, "&6&l--- Lista gildii ---");
        for (Guild g : gm().all()) {
            Msg.raw(p, "&6[" + g.getTag() + "] &f" + g.getName() + " &7- " + g.size() + "/" + g.getSlots()
                    + " członków, teren " + g.sideLength() + "x" + g.sideLength());
        }
    }

    private void territory(Player p) {
        Guild g = mine(p);
        if (g == null) return;
        int h = g.half();
        int max = plugin.getConfig().getInt("guild.max-territory-level", 10);
        Msg.raw(p, "&6&lTeren gildii [" + g.getTag() + "]");
        Msg.raw(p, "&7Środek (serce): &f" + g.getHx() + ", " + g.getHy() + ", " + g.getHz());
        Msg.raw(p, "&7Rozmiar: &f" + g.sideLength() + "x" + g.sideLength() + " &7(poziom " + g.getLevel() + "/" + max + ")");
        Msg.raw(p, "&7X: &f" + (g.getHx() - h) + " &7do &f" + (g.getHx() + h)
                + " &7| Z: &f" + (g.getHz() - h) + " &7do &f" + (g.getHz() + h));
        if (g.getLevel() < max) {
            Msg.raw(p, "&7Następne powiększenie: &f"
                    + items().format(items().scaled("upgrades.territory-cost", g.getLevel() + 1)));
        }
    }

    private void heart(Player p) {
        Guild g = mine(p);
        if (g == null) return;
        Msg.raw(p, "&6&lSerce gildii [" + g.getTag() + "]");
        Msg.raw(p, "&7HP: &c" + (int) Math.ceil(g.getHp()) + "&7/&f" + (int) plugin.hearts().maxHp());
        Msg.raw(p, "&7Lokalizacja: &f" + g.getHx() + ", " + g.getHy() + ", " + g.getHz());
        WarManager.War w = plugin.wars().activeWar(g);
        if (w != null) {
            Msg.raw(p, "&cTrwa wojna - serce można atakować! Regeneracja wstrzymana.");
        } else {
            Msg.raw(p, "&7Regeneracja: &f+" + plugin.getConfig().getDouble("heart.regen-hp", 1) + " HP / "
                    + (plugin.getConfig().getLong("heart.regen-interval-seconds", 300) / 60) + " min. &7Leczenie: złocisty melon (+"
                    + plugin.getConfig().getInt("heart.heal-amount", 5) + " HP)");
        }
    }

    // ---------- rozwój ----------

    private void upgrade(Player p, String[] args) {
        Guild g = mineManager(p);
        if (g == null) return;
        FileConfiguration cfg = plugin.getConfig();
        int maxSlots = cfg.getInt("guild.max-slots", 10);
        int maxLevel = cfg.getInt("guild.max-territory-level", 10);
        if (args.length < 2) {
            Msg.raw(p, "&6&lRozwój gildii");
            Msg.raw(p, "&e/g ulepsz slot &7- +1 miejsce (" + g.getSlots() + "/" + maxSlots + "), koszt: &f"
                    + items().format(items().cost("upgrades.slot-cost")));
            Msg.raw(p, "&e/g ulepsz teren &7- +4 bloki w każdą stronę (poziom " + g.getLevel() + "/" + maxLevel + "), koszt: &f"
                    + items().format(items().scaled("upgrades.territory-cost", g.getLevel() + 1)));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "slot" -> {
                if (g.getSlots() >= maxSlots) {
                    Msg.send(p, "&cOsiągnięto maksymalną liczbę miejsc (" + maxSlots + ").");
                    return;
                }
                Map<Material, Integer> cost = items().cost("upgrades.slot-cost");
                if (!items().has(p, cost)) {
                    Msg.send(p, "&cPotrzebujesz: &f" + items().format(cost));
                    return;
                }
                items().take(p, cost);
                g.setSlots(g.getSlots() + 1);
                gm().save(g);
                notifyGuild(g, "&aGildia ma teraz " + g.getSlots() + " miejsc.");
            }
            case "teren" -> {
                if (g.getLevel() >= maxLevel) {
                    Msg.send(p, "&cTeren ma już maksymalny rozmiar.");
                    return;
                }
                Map<Material, Integer> cost = items().scaled("upgrades.territory-cost", g.getLevel() + 1);
                if (!items().has(p, cost)) {
                    Msg.send(p, "&cPotrzebujesz: &f" + items().format(cost));
                    return;
                }
                items().take(p, cost);
                g.setLevel(g.getLevel() + 1);
                gm().save(g);
                notifyGuild(g, "&aTeren powiększony do " + g.sideLength() + "x" + g.sideLength() + ".");
            }
            default -> Msg.send(p, "&cUżycie: /g ulepsz [slot|teren]");
        }
    }

    // ---------- wojny ----------

    private void declareWar(Player p, String[] args) {
        Guild g = mineManager(p);
        if (g == null) return;
        if (args.length < 2) {
            Msg.send(p, "&cUżycie: /g wojna <tag> [GG:MM]");
            return;
        }
        Guild target = gm().byTag(args[1]);
        if (target == null) {
            Msg.send(p, "&cNie ma gildii o tagu " + args[1] + ".");
            return;
        }
        if (target == g) {
            Msg.send(p, "&cNie możesz wypowiedzieć wojny własnej gildii.");
            return;
        }
        int minDeclare = plugin.getConfig().getInt("war.min-members-to-declare", 3);
        if (g.size() < minDeclare) {
            Msg.send(p, "&cGildia musi mieć minimum " + minDeclare + " członków, by wypowiedzieć wojnę.");
            return;
        }
        String hhmm = args.length >= 3 ? args[2] : null;
        WarManager.Plan plan = plugin.wars().plan(g, target, hhmm);
        if (plan.error() != null) {
            Msg.send(p, "&c" + plan.error());
            return;
        }
        Map<Material, Integer> cost = items().cost("war.cost");
        if (!items().has(p, cost)) {
            Msg.send(p, "&cKoszt wypowiedzenia wojny: &f" + items().format(cost));
            return;
        }
        items().take(p, cost);
        WarManager.War w = plugin.wars().schedule(g, target, plan.start());
        Bukkit.broadcastMessage(Msg.c(Msg.PREFIX + "&c&lWOJNA WYPOWIEDZIANA! &6[" + g.getTag() + "] &7wypowiada wojnę &6["
                + target.getTag() + "]&7. Start: &f" + plugin.wars().fmt(w.startMs) + " &7(czas trwania: "
                + plugin.getConfig().getInt("war.duration-minutes", 60) + " min)."));
    }

    private void warStatus(Player p) {
        Guild g = mine(p);
        if (g == null) return;
        List<WarManager.War> list = plugin.wars().warsOf(g);
        if (list.isEmpty()) {
            Msg.send(p, "Brak zaplanowanych i trwających wojen.");
            return;
        }
        Collections.sort(list, (a, b) -> Long.compare(a.startMs, b.startMs));
        long now = System.currentTimeMillis();
        Msg.raw(p, "&6&l--- Wojny gildii [" + g.getTag() + "] ---");
        for (WarManager.War w : list) {
            Guild opp = plugin.wars().opponent(w, g);
            String oppTag = opp == null ? "?" : opp.getTag();
            if (w.state == WarManager.State.ACTIVE) {
                Msg.raw(p, "&c● TRWA &7vs &6[" + oppTag + "] &7- koniec za " + WarManager.duration(w.endMs - now));
            } else {
                Msg.raw(p, "&e● Zaplanowana &7vs &6[" + oppTag + "] &7- start &f" + plugin.wars().fmt(w.startMs)
                        + " &7(za " + WarManager.duration(w.startMs - now) + ")");
            }
        }
    }

    // ---------- serce: przenoszenie, rozwiązanie ----------

    private void moveHeart(Player p) {
        Guild g = mineLeader(p);
        if (g == null) return;
        if (!plugin.wars().warsOf(g).isEmpty()) {
            Msg.send(p, "&cNie można przenieść serca, gdy gildia ma zaplanowaną lub trwającą wojnę.");
            return;
        }
        long cooldown = plugin.getConfig().getLong("heart.move-cooldown-hours", 24) * 3_600_000L;
        long left = g.getLastMove() + cooldown - System.currentTimeMillis();
        if (left > 0) {
            Msg.send(p, "&cSerce można przenieść dopiero za " + WarManager.duration(left) + ".");
            return;
        }
        Location loc = p.getLocation().getBlock().getLocation();
        String err = gm().checkSite(loc, g);
        if (err != null) {
            Msg.send(p, "&c" + err);
            return;
        }
        Map<Material, Integer> cost = items().cost("heart.move-cost");
        if (!items().has(p, cost)) {
            Msg.send(p, "&cKoszt przeniesienia serca: &f" + items().format(cost));
            return;
        }
        items().take(p, cost);
        plugin.hearts().remove(g);
        g.setHeart(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        g.setLastMove(System.currentTimeMillis());
        gm().save(g);
        plugin.hearts().ensure(g);
        notifyGuild(g, "&aSerce gildii zostało przeniesione. Teren przesunięty wokół nowego miejsca.");
    }

    private void disband(Player p, String[] args) {
        Guild g = mineLeader(p);
        if (g == null) return;
        if (args.length < 2 || !args[1].equalsIgnoreCase("potwierdz")) {
            Msg.send(p, "&cTo trwale rozwiąże gildię. Wpisz &e/g rozwiaz potwierdz&c, aby potwierdzić.");
            return;
        }
        Bukkit.broadcastMessage(Msg.c(Msg.PREFIX + "&eGildia &6[" + g.getTag() + "] " + g.getName() + " &ezostała rozwiązana przez Szefa."));
        gm().dissolve(g);
    }

    // ---------- tab ----------

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBS) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
            return out;
        }
        if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "zapros" -> {
                    for (Player t : Bukkit.getOnlinePlayers()) {
                        if (t.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(t.getName());
                    }
                }
                case "usun", "szef", "zastepca" -> {
                    if (sender instanceof Player pl) {
                        Guild g = gm().byPlayer(pl.getUniqueId());
                        if (g != null) {
                            for (Guild.Member m : g.members().values()) {
                                if (m.name.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(m.name);
                            }
                        }
                    }
                }
                case "info", "wojna" -> {
                    for (Guild g : gm().all()) {
                        if (g.getTag().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(g.getTag());
                    }
                }
                case "ulepsz" -> {
                    for (String s : List.of("slot", "teren")) {
                        if (s.startsWith(prefix)) out.add(s);
                    }
                }
                case "rozwiaz" -> out.add("potwierdz");
                default -> { }
            }
        }
        return out;
    }
}
