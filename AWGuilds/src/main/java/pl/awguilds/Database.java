package pl.awguilds;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class Database {
    public interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private final AWGuilds plugin;
    private Connection conn;

    public Database(AWGuilds plugin) {
        this.plugin = plugin;
    }

    public synchronized void open() throws Exception {
        Class.forName("org.sqlite.JDBC");
        plugin.getDataFolder().mkdirs();
        File f = new File(plugin.getDataFolder(), "awguilds.db");
        conn = DriverManager.getConnection("jdbc:sqlite:" + f.getAbsolutePath());
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL");
            st.execute("CREATE TABLE IF NOT EXISTS guilds ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "name TEXT NOT NULL UNIQUE,"
                    + "tag TEXT NOT NULL UNIQUE,"
                    + "leader TEXT NOT NULL,"
                    + "world TEXT NOT NULL,"
                    + "hx INTEGER NOT NULL, hy INTEGER NOT NULL, hz INTEGER NOT NULL,"
                    + "level INTEGER NOT NULL DEFAULT 0,"
                    + "slots INTEGER NOT NULL DEFAULT 3,"
                    + "hp REAL NOT NULL,"
                    + "last_regen INTEGER NOT NULL,"
                    + "last_move INTEGER NOT NULL DEFAULT 0,"
                    + "created INTEGER NOT NULL)");
            st.execute("CREATE TABLE IF NOT EXISTS members ("
                    + "uuid TEXT PRIMARY KEY,"
                    + "guild_id INTEGER NOT NULL,"
                    + "name TEXT NOT NULL,"
                    + "rank TEXT NOT NULL)");
            st.execute("CREATE TABLE IF NOT EXISTS wars ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "attacker INTEGER NOT NULL,"
                    + "defender INTEGER NOT NULL,"
                    + "start_ms INTEGER NOT NULL,"
                    + "end_ms INTEGER NOT NULL,"
                    + "state TEXT NOT NULL,"
                    + "result TEXT)");
            st.execute("CREATE TABLE IF NOT EXISTS homes ("
                    + "uuid TEXT PRIMARY KEY,"
                    + "world TEXT NOT NULL,"
                    + "x REAL NOT NULL, y REAL NOT NULL, z REAL NOT NULL,"
                    + "yaw REAL NOT NULL, pitch REAL NOT NULL)");
        }
    }

    public synchronized void close() {
        try {
            if (conn != null && !conn.isClosed()) conn.close();
        } catch (SQLException ignored) {
        }
    }

    private void bind(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
    }

    public synchronized int update(String sql, Object... params) {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("SQL error: " + sql, e);
        }
    }

    public synchronized long insert(String sql, Object... params) {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("SQL error: " + sql, e);
        }
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT last_insert_rowid()")) {
            return rs.next() ? rs.getLong(1) : -1L;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) {
        List<T> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapper.map(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("SQL error: " + sql, e);
        }
        return out;
    }
}
