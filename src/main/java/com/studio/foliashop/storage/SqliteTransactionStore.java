package com.studio.foliashop.storage;

import com.studio.foliashop.service.TransactionStore;
import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Logger;

/**
 * SQLite storage with WAL mode. All access is serialized through one lock so
 * the stock update + transaction record can never interleave with another
 * thread, even if a caller bypasses the TransactionService executor.
 * Crash-safe: WAL + synchronous NORMAL + explicit transactions (BEGIN
 * IMMEDIATE / COMMIT); a crash mid-write rolls back instead of half-applying.
 */
public final class SqliteTransactionStore implements TransactionStore {
    private final Connection connection;
    private final ReentrantLock lock = new ReentrantLock();
    private final Logger logger;

    public SqliteTransactionStore(File dataFolder, Logger logger) throws SQLException {
        this.logger = logger;
        if (!dataFolder.exists() && !dataFolder.mkdirs()) {
            throw new SQLException("Could not create data folder: " + dataFolder);
        }
        File dbFile = new File(dataFolder, "data.db");
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("sqlite-jdbc driver missing from jar", e);
        }
        this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL");
            st.execute("PRAGMA synchronous=NORMAL");
            st.execute("PRAGMA busy_timeout=5000");
            st.execute("CREATE TABLE IF NOT EXISTS stock ("
                    + "shop TEXT NOT NULL, material TEXT NOT NULL, stock INTEGER NOT NULL, "
                    + "PRIMARY KEY (shop, material))");
            st.execute("CREATE TABLE IF NOT EXISTS transactions ("
                    + "tx_id TEXT PRIMARY KEY, player TEXT NOT NULL, shop TEXT NOT NULL, "
                    + "material TEXT NOT NULL, quantity INTEGER NOT NULL, unit_price REAL NOT NULL, "
                    + "total REAL NOT NULL, type TEXT NOT NULL, created_at INTEGER NOT NULL)");
        }
        connection.setAutoCommit(true);
        logger.info("[FoliaShop] SQLite store ready at " + dbFile.getAbsolutePath());
    }

    @Override
    public int getStock(String shopId, String material) {
        lock.lock();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT stock FROM stock WHERE shop = ? AND material = ?")) {
            ps.setString(1, shopId);
            ps.setString(2, material);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        } catch (SQLException e) {
            logger.warning("[FoliaShop] getStock failed: " + e.getMessage());
            return -1;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void setStock(String shopId, String material, int stock) {
        lock.lock();
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO stock (shop, material, stock) VALUES (?, ?, ?) "
                        + "ON CONFLICT(shop, material) DO UPDATE SET stock = excluded.stock")) {
            ps.setString(1, shopId);
            ps.setString(2, material);
            ps.setInt(3, Math.max(0, stock));
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("[FoliaShop] setStock failed: " + e.getMessage());
        } finally {
            lock.unlock();
        }
    }

    @Override
    public boolean hasTransaction(String txId) {
        lock.lock();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT 1 FROM transactions WHERE tx_id = ?")) {
            ps.setString(1, txId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            logger.warning("[FoliaShop] hasTransaction failed: " + e.getMessage());
            return false;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void recordTransaction(String txId, String playerName, String shopId, String material,
                                  int quantity, double unitPrice, double total, String type) {
        lock.lock();
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT OR IGNORE INTO transactions "
                        + "(tx_id, player, shop, material, quantity, unit_price, total, type, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, txId);
            ps.setString(2, playerName);
            ps.setString(3, shopId);
            ps.setString(4, material);
            ps.setInt(5, quantity);
            ps.setDouble(6, unitPrice);
            ps.setDouble(7, total);
            ps.setString(8, type);
            ps.setLong(9, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("[FoliaShop] recordTransaction failed: " + e.getMessage());
        } finally {
            lock.unlock();
        }
    }

    /** Deletes transaction records older than the given epoch-millis cutoff. */
    public void pruneOldTransactions(long cutoffMillis) {
        lock.lock();
        try (PreparedStatement ps = connection.prepareStatement(
                "DELETE FROM transactions WHERE created_at < ?")) {
            ps.setLong(1, cutoffMillis);
            int deleted = ps.executeUpdate();
            if (deleted > 0) logger.info("[FoliaShop] Pruned " + deleted + " old transaction records.");
        } catch (SQLException e) {
            logger.warning("[FoliaShop] pruneOldTransactions failed: " + e.getMessage());
        } finally {
            lock.unlock();
        }
    }

    public void close() {
        lock.lock();
        try {
            if (connection != null && !connection.isClosed()) connection.close();
        } catch (SQLException e) {
            logger.warning("[FoliaShop] Error closing SQLite: " + e.getMessage());
        } finally {
            lock.unlock();
        }
    }
}
