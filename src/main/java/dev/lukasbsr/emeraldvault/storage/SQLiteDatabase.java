package dev.lukasbsr.emeraldvault.storage;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.PendingSavingsTransfer;
import dev.lukasbsr.emeraldvault.model.Transaction;
import dev.lukasbsr.emeraldvault.model.TransactionStorageStats;

import java.io.File;
import java.sql.*;
import java.util.*;

public class SQLiteDatabase implements Database {

    private final EmeraldVault plugin;
    private Connection connection;

    public SQLiteDatabase(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @Override
    public void initialize() {
        try {
            File dbFile = new File(plugin.getDataFolder(), plugin.getConfig().getString("database.sqlite.file", "emeraldvault.db"));
            plugin.getDataFolder().mkdirs();
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());

            try (Statement st = connection.createStatement()) {
                st.execute("""
                    CREATE TABLE IF NOT EXISTS bank_accounts (
                        uuid TEXT PRIMARY KEY,
                        player_name TEXT NOT NULL,
                        balance INTEGER NOT NULL DEFAULT 0,
                        interest_balance INTEGER NOT NULL DEFAULT 0,
                        level INTEGER NOT NULL DEFAULT 1,
                        last_interest_payout INTEGER NOT NULL DEFAULT 0,
                        interest_last_tracked INTEGER NOT NULL DEFAULT 0,
                        interest_online_seconds INTEGER NOT NULL DEFAULT 0,
                        interest_offline_seconds INTEGER NOT NULL DEFAULT 0,
                        interest_accrued REAL NOT NULL DEFAULT 0,
                        interest_tracking_online INTEGER NOT NULL DEFAULT 0,
                        auto_deposit INTEGER NOT NULL DEFAULT 1
                    )
                """);
                st.execute("""
                    CREATE TABLE IF NOT EXISTS transactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        uuid TEXT NOT NULL,
                        type TEXT NOT NULL,
                        amount INTEGER NOT NULL,
                        timestamp INTEGER NOT NULL,
                        related_player TEXT
                    )
                """);
                st.execute("""
                    CREATE TABLE IF NOT EXISTS savings_transfers (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        uuid TEXT NOT NULL,
                        type TEXT NOT NULL,
                        amount INTEGER NOT NULL,
                        unlock_time INTEGER NOT NULL,
                        created_at INTEGER NOT NULL
                    )
                """);
                st.execute("CREATE INDEX IF NOT EXISTS idx_transactions_uuid ON transactions(uuid)");
                st.execute("CREATE INDEX IF NOT EXISTS idx_savings_transfers_uuid ON savings_transfers(uuid)");
                // Migration: add bank_funded column for existing databases
                try {
                    st.execute("ALTER TABLE bank_accounts ADD COLUMN bank_funded INTEGER NOT NULL DEFAULT 0");
                } catch (SQLException ignored) {} // already exists
                try {
                    st.execute("ALTER TABLE bank_accounts ADD COLUMN interest_last_tracked INTEGER NOT NULL DEFAULT 0");
                } catch (SQLException ignored) {} // already exists
                try {
                    st.execute("ALTER TABLE bank_accounts ADD COLUMN interest_online_seconds INTEGER NOT NULL DEFAULT 0");
                } catch (SQLException ignored) {} // already exists
                try {
                    st.execute("ALTER TABLE bank_accounts ADD COLUMN interest_offline_seconds INTEGER NOT NULL DEFAULT 0");
                } catch (SQLException ignored) {} // already exists
                try {
                    st.execute("ALTER TABLE bank_accounts ADD COLUMN interest_accrued REAL NOT NULL DEFAULT 0");
                } catch (SQLException ignored) {} // already exists
                try {
                    st.execute("ALTER TABLE bank_accounts ADD COLUMN interest_tracking_online INTEGER NOT NULL DEFAULT 0");
                } catch (SQLException ignored) {} // already exists
            }

            plugin.getLogger().info("SQLite database initialized.");
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to initialize SQLite database: " + e.getMessage());
        }
    }

    @Override
    public void close() {
        try {
            if (connection != null && !connection.isClosed()) connection.close();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error closing database: " + e.getMessage());
        }
    }

    @Override
    public BankAccount getAccount(UUID uuid) {
        String sql = "SELECT * FROM bank_accounts WHERE uuid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return new BankAccount(
                        uuid,
                        rs.getLong("balance"),
                        rs.getLong("interest_balance"),
                        rs.getInt("level"),
                        rs.getLong("last_interest_payout"),
                        rs.getLong("interest_last_tracked"),
                        rs.getLong("interest_online_seconds"),
                        rs.getLong("interest_offline_seconds"),
                        rs.getDouble("interest_accrued"),
                        rs.getInt("interest_tracking_online") == 1,
                        rs.getInt("auto_deposit") == 1,
                        rs.getInt("bank_funded") == 1
                );
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Error fetching account: " + e.getMessage());
        }
        return null;
    }

    @Override
    public void saveAccount(BankAccount account) {
        String sql = """
            UPDATE bank_accounts SET balance=?, interest_balance=?, level=?,
            last_interest_payout=?, interest_last_tracked=?, interest_online_seconds=?,
            interest_offline_seconds=?, interest_accrued=?, interest_tracking_online=?,
            auto_deposit=?, bank_funded=?
            WHERE uuid=?
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, account.getBalance());
            ps.setLong(2, account.getInterestBalance());
            ps.setInt(3, account.getLevel());
            ps.setLong(4, account.getLastInterestPayout());
            ps.setLong(5, account.getInterestLastTracked());
            ps.setLong(6, account.getInterestOnlineSeconds());
            ps.setLong(7, account.getInterestOfflineSeconds());
            ps.setDouble(8, account.getInterestAccrued());
            ps.setInt(9, account.isInterestTrackingOnline() ? 1 : 0);
            ps.setInt(10, account.isAutoDepositEnabled() ? 1 : 0);
            ps.setInt(11, account.isBankFundedEnabled() ? 1 : 0);
            ps.setString(12, account.getPlayerUuid().toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Error saving account: " + e.getMessage());
        }
    }

    @Override
    public void createAccount(UUID uuid, String playerName) {
        String sql = "INSERT OR IGNORE INTO bank_accounts (uuid, player_name, auto_deposit) VALUES (?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, playerName);
            ps.setInt(3, plugin.getConfigManager().isAutoDepositEnabledByDefault() ? 1 : 0);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Error creating account: " + e.getMessage());
        }
    }

    @Override
    public void logTransaction(Transaction transaction) {
        String sql = "INSERT INTO transactions (uuid, type, amount, timestamp, related_player) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, transaction.getPlayerUuid().toString());
            ps.setString(2, transaction.getType().name());
            ps.setLong(3, transaction.getAmount());
            ps.setLong(4, transaction.getTimestamp());
            ps.setString(5, transaction.getRelatedPlayer());
            ps.executeUpdate();
            pruneTransactionsIfEnabled(transaction.getPlayerUuid());
        } catch (SQLException e) {
            plugin.getLogger().severe("Error logging transaction: " + e.getMessage());
        }
    }

    private void pruneTransactionsIfEnabled(UUID uuid) {
        if (!plugin.getConfigManager().isTransactionAutoPruneEnabled()) return;
        pruneOldTransactions(uuid, plugin.getConfigManager().getAutoPruneKeepNewestTransactions());
    }

    @Override
    public List<Transaction> getRecentTransactions(UUID uuid, int limit) {
        return getRecentTransactions(uuid, limit, 0);
    }

    @Override
    public List<Transaction> getRecentTransactions(UUID uuid, int limit, int offset) {
        return getRecentTransactions(uuid, Collections.emptySet(), limit, offset);
    }

    @Override
    public List<Transaction> getRecentTransactions(UUID uuid, Set<Transaction.Type> types, int limit, int offset) {
        boolean filtered = types != null && !types.isEmpty();
        String placeholders = filtered ? String.join(",", Collections.nCopies(types.size(), "?")) : "";
        String sql = "SELECT * FROM transactions WHERE uuid = ?"
                + (filtered ? " AND type IN (" + placeholders + ")" : "")
                + " ORDER BY timestamp DESC, id DESC LIMIT ? OFFSET ?";
        List<Transaction> list = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            int index = 1;
            ps.setString(index++, uuid.toString());
            if (filtered) {
                for (Transaction.Type type : types) {
                    ps.setString(index++, type.name());
                }
            }
            ps.setInt(index++, limit);
            ps.setInt(index, offset);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new Transaction(
                        uuid,
                        Transaction.Type.valueOf(rs.getString("type")),
                        rs.getLong("amount"),
                        rs.getLong("timestamp"),
                        rs.getString("related_player")
                ));
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Error fetching transactions: " + e.getMessage());
        }
        return list;
    }

    @Override
    public long countTransactions(UUID uuid, Set<Transaction.Type> types) {
        boolean filtered = types != null && !types.isEmpty();
        String placeholders = filtered ? String.join(",", Collections.nCopies(types.size(), "?")) : "";
        String sql = "SELECT COUNT(*) AS count FROM transactions WHERE uuid = ?"
                + (filtered ? " AND type IN (" + placeholders + ")" : "");
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            int index = 1;
            ps.setString(index++, uuid.toString());
            if (filtered) {
                for (Transaction.Type type : types) {
                    ps.setString(index++, type.name());
                }
            }
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return rs.getLong("count");
        } catch (SQLException e) {
            plugin.getLogger().severe("Error counting transactions: " + e.getMessage());
        }
        return 0;
    }

    @Override
    public TransactionStorageStats getTransactionStorageStats() {
        return getTransactionStorageStats(null);
    }

    @Override
    public TransactionStorageStats getTransactionStorageStats(UUID uuid) {
        String sql = """
            SELECT COUNT(*) AS count,
                   COALESCE(SUM(
                       LENGTH(uuid) + LENGTH(type) + LENGTH(CAST(amount AS TEXT)) +
                       LENGTH(CAST(timestamp AS TEXT)) + COALESCE(LENGTH(related_player), 0) + 32
                   ), 0) AS bytes
            FROM transactions
        """ + (uuid != null ? " WHERE uuid = ?" : "");
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            if (uuid != null) ps.setString(1, uuid.toString());
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return new TransactionStorageStats(rs.getLong("count"), rs.getLong("bytes"));
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Error calculating transaction storage stats: " + e.getMessage());
        }
        return new TransactionStorageStats(0, 0);
    }

    @Override
    public long pruneOldTransactions(UUID uuid, int keepNewest) {
        String sql = """
            DELETE FROM transactions
            WHERE uuid = ?
              AND id NOT IN (
                  SELECT id FROM transactions
                  WHERE uuid = ?
                  ORDER BY timestamp DESC, id DESC
                  LIMIT ?
              )
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, uuid.toString());
            ps.setInt(3, Math.max(0, keepNewest));
            return ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Error pruning old transactions: " + e.getMessage());
            return 0;
        }
    }

    @Override
    public void addSavingsTransfer(PendingSavingsTransfer transfer) {
        String sql = "INSERT INTO savings_transfers (uuid, type, amount, unlock_time, created_at) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, transfer.getPlayerUuid().toString());
            ps.setString(2, transfer.getType().name());
            ps.setLong(3, transfer.getAmount());
            ps.setLong(4, transfer.getUnlockTime());
            ps.setLong(5, transfer.getCreatedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Error adding savings transfer: " + e.getMessage());
        }
    }

    @Override
    public List<PendingSavingsTransfer> getSavingsTransfers(UUID uuid) {
        String sql = "SELECT * FROM savings_transfers WHERE uuid = ? ORDER BY unlock_time ASC, id ASC";
        List<PendingSavingsTransfer> list = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new PendingSavingsTransfer(
                        rs.getLong("id"),
                        uuid,
                        PendingSavingsTransfer.Type.valueOf(rs.getString("type")),
                        rs.getLong("amount"),
                        rs.getLong("unlock_time"),
                        rs.getLong("created_at")
                ));
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Error fetching savings transfers: " + e.getMessage());
        }
        return list;
    }

    @Override
    public void updateSavingsTransferAmount(long id, long amount) {
        String sql = "UPDATE savings_transfers SET amount = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, amount);
            ps.setLong(2, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Error updating savings transfer: " + e.getMessage());
        }
    }

    @Override
    public void deleteSavingsTransfer(long id) {
        String sql = "DELETE FROM savings_transfers WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Error deleting savings transfer: " + e.getMessage());
        }
    }

    @Override
    public List<BankAccount> getTopBalances(int limit) {
        String sql = "SELECT * FROM bank_accounts ORDER BY balance DESC LIMIT ?";
        List<BankAccount> list = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, limit);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new BankAccount(
                        UUID.fromString(rs.getString("uuid")),
                        rs.getLong("balance"),
                        rs.getLong("interest_balance"),
                        rs.getInt("level"),
                        rs.getLong("last_interest_payout"),
                        rs.getLong("interest_last_tracked"),
                        rs.getLong("interest_online_seconds"),
                        rs.getLong("interest_offline_seconds"),
                        rs.getDouble("interest_accrued"),
                        rs.getInt("interest_tracking_online") == 1,
                        rs.getInt("auto_deposit") == 1,
                        rs.getInt("bank_funded") == 1
                ));
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Error fetching top balances: " + e.getMessage());
        }
        return list;
    }

    @Override
    public void resetAllAccountData() {
        try (Statement st = connection.createStatement()) {
            st.execute("""
                UPDATE bank_accounts
                SET balance = 0,
                    interest_balance = 0,
                    level = 1,
                    last_interest_payout = 0,
                    interest_last_tracked = 0,
                    interest_online_seconds = 0,
                    interest_offline_seconds = 0,
                    interest_accrued = 0,
                    interest_tracking_online = 0,
                    auto_deposit = 1,
                    bank_funded = 0
            """);
            st.execute("DELETE FROM savings_transfers");
            st.execute("DELETE FROM transactions");
        } catch (SQLException e) {
            plugin.getLogger().severe("Error resetting all account data: " + e.getMessage());
        }
    }
}
