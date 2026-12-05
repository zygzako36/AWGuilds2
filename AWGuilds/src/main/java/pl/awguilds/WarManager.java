package pl.awguilds;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class WarManager {
    public enum State { SCHEDULED, ACTIVE, ENDED }

    public static final class War {
        public final int id;
        public final int attackerId;
        public final int defenderId;
        public final long startMs;
        public final long endMs;
        public State state;

        public War(int id, int attackerId, int defenderId, long startMs, long endMs, State state) {
            this.id = id;
            this.attackerId = attackerId;
            this.defenderId = defenderId;
            this.startMs = startMs;
            this.endMs = endMs;
            this.state = state;
        }

        public boolean involves(Guild g) {
            return g.getId() == attackerId || g.getId() == defenderId;
        }
    }

    public record Plan(long start, String error) {}

    private final AWGuilds plugin;
    private final List<War> wars = new ArrayList<>();
    private final Set<String> reminded = new HashSet<>();

    public WarManager(AWGuilds plugin) {
        this.plugin = plugin;
    }

    // ---------- ładowanie ----------

    public void load() {
        List<War> list = plugin.db().query(
                "SELECT id,attacker,defender,start_ms,end_ms,state FROM wars WHERE state IN ('SCHEDULED','ACTIVE')",
                rs -> new War(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getLong(4), rs.getLong(5),
                        State.valueOf(rs.getString(6))));
        wars.addAll(list);
        plugin.getLogger().info("Wczytano wojen (zaplanowane/trwające): " + wars.size());
    }

    // ---------- zapytania ----------

    public List<War> warsOf(Guild g) {
        List<War> out = new ArrayList<>();
        for (War w : wars) {
            if (w.involves(g)) out.add(w);
        }
        return out;
    }

    public War activeWar(Guild g) {
        for (War w : wars) {
            if (w.state == State.ACTIVE && w.involves(g)) return w;
        }
        return null;
    }

    public boolean atWar(Guild a, Guild b) {
        for (War w : wars) {
            if (w.state == State.ACTIVE && w.involves(a) && w.involves(b)) return true;
        }
        return false;
    }

    public Guild opponent(War w, Guild g) {
        int other = (w.attackerId == g.getId()) ? w.defenderId : w.attackerId;
        return plugin.guilds().byId(other);
    }

    // ---------- czas ----------

    private ZoneId zone() {
        try {
            return ZoneId.of(plugin.getConfig().getString("war.timezone", "Europe/Warsaw"));
        } catch (Exception e) {
            return ZoneId.of("Europe/Warsaw");
        }
    }

    public String fmt(long ms) {
        return DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(zone()).format(Instant.ofEpochMilli(ms));
    }

    public static String duration(long ms) {
        long min = Math.max(0, ms) / 60000L;
        long h = min / 60;
        long m = min % 60;
        return h > 0 ? h + " h " + m + " min" : m + " min";
    }

    private boolean inWindow(long ms) {
        int h = Instant.ofEpochMilli(ms).atZone(zone()).getHour();
        int from = plugin.getConfig().getInt("war.window-start-hour", 16);
        int to = plugin.getConfig().getInt("war.window-end-hour", 24);
        return h >= from && h < to;
    }

    private long gapMs() {
        long dur = plugin.getConfig().getLong("war.duration-minutes", 60);
        long prot = plugin.getConfig().getLong("war.protection-minutes", 15);
        return (dur + prot) * 60_000L;
    }

    private boolean conflict(Guild a, Guild b, long start) {
        long gap = gapMs();
        for (War w : wars) {
            if ((w.involves(a) || w.involves(b)) && Math.abs(w.startMs - start) < gap) return true;
        }
        return false;
    }

    // ---------- planowanie ----------

    /** Wylicza termin startu (lub błąd). Niczego nie zapisuje. */
    public Plan plan(Guild attacker, Guild defender, String hhmm) {
        long now = System.currentTimeMillis();
        long earliest = now + plugin.getConfig().getLong("war.notice-hours", 15) * 3_600_000L;
        ZoneId zone = zone();

        if (hhmm != null) {
            LocalTime t;
            try {
                t = LocalTime.parse(hhmm);
            } catch (DateTimeParseException e) {
                return new Plan(0, "Podaj godzinę w formacie GG:MM, np. 18:30.");
            }
            ZonedDateTime cand = Instant.ofEpochMilli(earliest).atZone(zone).with(t).withSecond(0).withNano(0);
            if (cand.toInstant().toEpochMilli() < earliest) cand = cand.plusDays(1);
            long s = cand.toInstant().toEpochMilli();
            if (!inWindow(s)) {
                return new Plan(0, "Wojny mogą startować tylko w godzinach "
                        + plugin.getConfig().getInt("war.window-start-hour", 16) + ":00-"
                        + plugin.getConfig().getInt("war.window-end-hour", 24) + ":00.");
            }
            if (conflict(attacker, defender, s)) {
                return new Plan(0, "Ten termin koliduje z inną wojną lub ochroną po wojnie (wymagany odstęp "
                        + (gapMs() / 60000L) + " min). Spróbuj innej godziny albo pomiń godzinę.");
            }
            return new Plan(s, null);
        }

        long step = 15 * 60_000L;
        long s = ((earliest + step - 1) / step) * step;
        for (int i = 0; i < 7 * 96; i++, s += step) {
            if (inWindow(s) && !conflict(attacker, defender, s)) {
                return new Plan(s, null);
            }
        }
        return new Plan(0, "Nie znaleziono wolnego terminu w ciągu 7 dni.");
    }

    public War schedule(Guild attacker, Guild defender, long start) {
        long end = start + plugin.getConfig().getLong("war.duration-minutes", 60) * 60_000L;
        long id = plugin.db().insert("INSERT INTO wars(attacker,defender,start_ms,end_ms,state) VALUES(?,?,?,?,?)",
                attacker.getId(), defender.getId(), start, end, State.SCHEDULED.name());
        War w = new War((int) id, attacker.getId(), defender.getId(), start, end, State.SCHEDULED);
        wars.add(w);
        return w;
    }

    // ---------- cykl życia ----------

    public void tick() {
        long now = System.currentTimeMillis();
        for (War w : new ArrayList<>(wars)) {
            Guild a = plugin.guilds().byId(w.attackerId);
            Guild d = plugin.guilds().byId(w.defenderId);
            if (a == null || d == null) {
                finish(w, "CANCELLED");
                continue;
            }
            if (w.state == State.SCHEDULED) {
                if (now >= w.endMs) {
                    finish(w, "CANCELLED");
                    continue;
                }
                if (now >= w.startMs) {
                    activate(w, a, d, now);
                    continue;
                }
                long left = w.startMs - now;
                if (left <= 15 * 60_000L && reminded.add(w.id + ":15")) {
                    remind(a, d, "&eWojna &6[" + a.getTag() + "] vs [" + d.getTag() + "] &ezaczyna się za 15 minut!");
                }
                if (left <= 60_000L && reminded.add(w.id + ":1")) {
                    remind(a, d, "&cWojna &6[" + a.getTag() + "] vs [" + d.getTag() + "] &czaczyna się za minutę!");
                }
            } else if (w.state == State.ACTIVE && now >= w.endMs) {
                finish(w, "DRAW");
                a.setLastRegen(now);
                d.setLastRegen(now);
                Bukkit.broadcastMessage(Msg.c(Msg.PREFIX + "&eWojna &6[" + a.getTag() + "] vs [" + d.getTag()
                        + "] &ezakończyła się &fREMISEM&e. Obie gildie zachowują serca i tereny. Obowiązuje "
                        + plugin.getConfig().getInt("war.protection-minutes", 15) + " min ochrony."));
            }
        }
    }

    private void activate(War w, Guild a, Guild d, long now) {
        w.state = State.ACTIVE;
        plugin.db().update("UPDATE wars SET state=? WHERE id=?", State.ACTIVE.name(), w.id);
        a.setLastRegen(now);
        d.setLastRegen(now);
        plugin.hearts().ensure(a);
        plugin.hearts().ensure(d);
        Bukkit.broadcastMessage(Msg.c(Msg.PREFIX + "&c&lWOJNA! &6[" + a.getTag() + "] &7vs &6[" + d.getTag()
                + "] &7- trwa do &f" + fmt(w.endMs) + "&7. Serca można atakować!"));
    }

    private void remind(Guild a, Guild d, String msg) {
        notifyGuild(a, msg);
        notifyGuild(d, msg);
    }

    private void notifyGuild(Guild g, String msg) {
        for (UUID u : g.members().keySet()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) Msg.send(p, msg);
        }
    }

    /** Zamyka wojnę (usuwa z pamięci, zapisuje wynik). */
    private void finish(War w, String result) {
        w.state = State.ENDED;
        wars.remove(w);
        plugin.db().update("UPDATE wars SET state=?, result=? WHERE id=?", State.ENDED.name(), result, w.id);
    }

    /** Wywoływane, gdy HP serca spadnie do 0. */
    public void heartDestroyed(Guild loser) {
        War w = activeWar(loser);
        if (w == null) {
            loser.setHp(1);
            loser.markDirty();
            plugin.hearts().updateName(loser);
            return;
        }
        Guild winner = opponent(w, loser);
        finish(w, "WIN:" + (winner == null ? 0 : winner.getId()));
        Bukkit.broadcastMessage(Msg.c(Msg.PREFIX + "&c&lSERCE ZNISZCZONE! &7Gildia &6[" + loser.getTag() + "] "
                + loser.getName() + " &7przegrywa wojnę i zostaje rozwiązana."
                + (winner == null ? "" : " &aZwycięża &6[" + winner.getTag() + "]&a!")));
        if (winner != null) {
            winner.setLastRegen(System.currentTimeMillis());
            winner.markDirty();
        }
        plugin.guilds().dissolve(loser);
    }

    /** Gildia zniknęła - anuluj jej wojny. */
    public void onGuildRemoved(Guild g) {
        for (War w : new ArrayList<>(wars)) {
            if (w.involves(g)) finish(w, "CANCELLED");
        }
    }
}
