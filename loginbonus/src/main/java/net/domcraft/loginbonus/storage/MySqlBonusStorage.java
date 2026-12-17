package net.domcraft.loginbonus.storage;

import net.domcraft.loginbonus.model.PlayerBonus;
import net.domcraft.loginbonus.model.StreakRule;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.UUID;

/**
 * MySQL 保存。全鯖で同じ DB を向ける前提。
 *
 * <p>接続まわりは cooking の MySqlPlayerDataStorage と同じ作りにしてある
 * （caching_sha2_password のための allowPublicKeyRetrieval、autoReconnect は使わず
 * 借りるたびに isValid で確かめる）。
 *
 * <p>⚠ characterEncoding は <b>UTF-8</b>。utf8mb4 と書くと接続できない。
 */
public final class MySqlBonusStorage implements BonusStorage {

    private final JavaPlugin plugin;
    private final String url;
    private final String username;
    private final String password;
    private final String table;

    private final Deque<Connection> pool = new ArrayDeque<>();
    private volatile boolean closed = false;

    public MySqlBonusStorage(JavaPlugin plugin) {
        this.plugin = plugin;
        FileConfiguration config = plugin.getConfig();
        String host = config.getString("database.host", "localhost");
        int port = config.getInt("database.port", 3306);
        String db = config.getString("database.database", "minecraft");
        this.table = config.getString("database.table", "loginbonus_players");

        boolean useSsl = config.getBoolean("database.useSSL", false);
        boolean allowPublicKeyRetrieval = config.getBoolean("database.allowPublicKeyRetrieval", true);
        String charset = config.getString("database.characterEncoding", "UTF-8");
        String timezone = config.getString("database.serverTimezone", "Asia/Tokyo");

        this.url = "jdbc:mysql://" + host + ":" + port + "/" + db
                + "?useSSL=" + useSsl
                + "&allowPublicKeyRetrieval=" + allowPublicKeyRetrieval
                + "&useUnicode=true"
                + "&characterEncoding=" + charset
                + "&serverTimezone=" + timezone;
        this.username = config.getString("database.username", "root");
        this.password = config.getString("database.password", "");
    }

    /** 繋がって、テーブルが用意できたら true。 */
    public boolean init() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            plugin.getLogger().info("MySQL ドライバを明示ロードできませんでした。ServiceLoader に任せます。");
        }
        Connection conn = null;
        try {
            conn = borrow();
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("CREATE TABLE IF NOT EXISTS " + table + " ("
                        + "uuid CHAR(36) NOT NULL PRIMARY KEY,"
                        + "name VARCHAR(32) NOT NULL,"
                        + "last_claimed DATE NULL,"
                        + "streak INT NOT NULL DEFAULT 0,"
                        + "total_days INT NOT NULL DEFAULT 0,"
                        + "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP "
                        + "ON UPDATE CURRENT_TIMESTAMP"
                        + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            }
            return true;
        } catch (Exception e) {
            plugin.getLogger().severe("MySQL に繋げませんでした: " + e);
            return false;
        } finally {
            release(conn);
        }
    }

    @Override
    public PlayerBonus peek(UUID uuid, String name) throws StorageException {
        Connection conn = null;
        try {
            conn = borrow();
            PlayerBonus found = select(conn, uuid, name);
            return found == null ? PlayerBonus.empty(uuid, name) : found;
        } catch (SQLException e) {
            throw new StorageException("記録を読めませんでした", e);
        } finally {
            release(conn);
        }
    }

    @Override
    public Optional<PlayerBonus> claimToday(UUID uuid, String name, LocalDate today, StreakRule rule)
            throws StorageException {
        Connection conn = null;
        try {
            conn = borrow();
            PlayerBonus current = select(conn, uuid, name);

            if (current == null) {
                // 初めての人。他の鯖が同時に入れていたら 0 行になるので、その時は下の UPDATE へ回す
                try (PreparedStatement insert = conn.prepareStatement(
                        "INSERT IGNORE INTO " + table
                                + " (uuid, name, last_claimed, streak, total_days) VALUES (?, ?, ?, 1, 1)")) {
                    insert.setString(1, uuid.toString());
                    insert.setString(2, name);
                    insert.setDate(3, Date.valueOf(today));
                    if (insert.executeUpdate() == 1) {
                        return Optional.of(new PlayerBonus(uuid, name, today, 1, 1));
                    }
                }
                current = select(conn, uuid, name);
                if (current == null) {
                    throw new StorageException("記録を作れませんでした", null);
                }
            }

            if (current.claimedOn(today)) {
                return Optional.empty();
            }

            int streak = rule.nextStreak(current.lastClaimed(), current.streak(), today);
            try (PreparedStatement update = conn.prepareStatement(
                    "UPDATE " + table + " SET name = ?, last_claimed = ?, streak = ?, total_days = total_days + 1"
                            + " WHERE uuid = ? AND (last_claimed IS NULL OR last_claimed < ?)")) {
                update.setString(1, name);
                update.setDate(2, Date.valueOf(today));
                update.setInt(3, streak);
                update.setString(4, uuid.toString());
                update.setDate(5, Date.valueOf(today));
                if (update.executeUpdate() == 0) {
                    // 読んでから書くまでの間に、別の鯖で受け取られた
                    return Optional.empty();
                }
            }
            return Optional.of(new PlayerBonus(uuid, name, today, streak, current.totalDays() + 1));
        } catch (SQLException e) {
            throw new StorageException("受け取りを記録できませんでした", e);
        } finally {
            release(conn);
        }
    }

    @Override
    public void restore(PlayerBonus previous) throws StorageException {
        Connection conn = null;
        try {
            conn = borrow();
            try (PreparedStatement update = conn.prepareStatement(
                    "UPDATE " + table + " SET last_claimed = ?, streak = ?, total_days = ? WHERE uuid = ?")) {
                if (previous.lastClaimed() == null) {
                    update.setNull(1, java.sql.Types.DATE);
                } else {
                    update.setDate(1, Date.valueOf(previous.lastClaimed()));
                }
                update.setInt(2, previous.streak());
                update.setInt(3, previous.totalDays());
                update.setString(4, previous.uuid().toString());
                update.executeUpdate();
            }
        } catch (SQLException e) {
            throw new StorageException("巻き戻せませんでした", e);
        } finally {
            release(conn);
        }
    }

    @Override
    public void reset(UUID uuid) throws StorageException {
        Connection conn = null;
        try {
            conn = borrow();
            try (PreparedStatement delete = conn.prepareStatement("DELETE FROM " + table + " WHERE uuid = ?")) {
                delete.setString(1, uuid.toString());
                delete.executeUpdate();
            }
        } catch (SQLException e) {
            throw new StorageException("記録を消せませんでした", e);
        } finally {
            release(conn);
        }
    }

    private PlayerBonus select(Connection conn, UUID uuid, String name) throws SQLException {
        try (PreparedStatement select = conn.prepareStatement(
                "SELECT name, last_claimed, streak, total_days FROM " + table + " WHERE uuid = ?")) {
            select.setString(1, uuid.toString());
            try (ResultSet rs = select.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Date date = rs.getDate("last_claimed");
                return new PlayerBonus(uuid, name == null ? rs.getString("name") : name,
                        date == null ? null : date.toLocalDate(),
                        rs.getInt("streak"), rs.getInt("total_days"));
            }
        }
    }

    private Connection borrow() throws SQLException {
        synchronized (pool) {
            while (!pool.isEmpty()) {
                Connection conn = pool.pollLast();
                try {
                    if (conn.isValid(2)) {
                        return conn;
                    }
                    conn.close();
                } catch (SQLException ignored) {
                    // 壊れていた。開き直す
                }
            }
        }
        return DriverManager.getConnection(url, username, password);
    }

    private void release(Connection conn) {
        if (conn == null) {
            return;
        }
        if (closed) {
            closeQuietly(conn);
            return;
        }
        synchronized (pool) {
            if (pool.size() >= 4) {
                closeQuietly(conn);
                return;
            }
            pool.addLast(conn);
        }
    }

    private static void closeQuietly(Connection conn) {
        try {
            conn.close();
        } catch (SQLException ignored) {
            // 閉じられないものは諦める
        }
    }

    @Override
    public void close() {
        closed = true;
        synchronized (pool) {
            while (!pool.isEmpty()) {
                closeQuietly(pool.pollLast());
            }
        }
    }
}
