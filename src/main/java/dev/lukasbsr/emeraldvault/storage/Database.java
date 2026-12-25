package dev.lukasbsr.emeraldvault.storage;

import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.PendingSavingsTransfer;
import dev.lukasbsr.emeraldvault.model.Transaction;
import dev.lukasbsr.emeraldvault.model.TransactionStorageStats;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface Database {
    void initialize();
    void close();

    BankAccount getAccount(UUID uuid);
    void saveAccount(BankAccount account);
    void createAccount(UUID uuid, String playerName);

    void logTransaction(Transaction transaction);
    List<Transaction> getRecentTransactions(UUID uuid, int limit);
    List<Transaction> getRecentTransactions(UUID uuid, int limit, int offset);
    List<Transaction> getRecentTransactions(UUID uuid, Set<Transaction.Type> types, int limit, int offset);
    long countTransactions(UUID uuid, Set<Transaction.Type> types);
    TransactionStorageStats getTransactionStorageStats();
    TransactionStorageStats getTransactionStorageStats(UUID uuid);
    long pruneOldTransactions(UUID uuid, int keepNewest);

    void addSavingsTransfer(PendingSavingsTransfer transfer);
    List<PendingSavingsTransfer> getSavingsTransfers(UUID uuid);
    void updateSavingsTransferAmount(long id, long amount);
    void deleteSavingsTransfer(long id);

    List<BankAccount> getTopBalances(int limit);

    void resetAllAccountData();
}
