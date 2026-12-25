package dev.lukasbsr.emeraldvault.bank;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.LevelConfig;
import dev.lukasbsr.emeraldvault.model.PendingSavingsTransfer;
import dev.lukasbsr.emeraldvault.model.Transaction;
import dev.lukasbsr.emeraldvault.util.ItemCounter;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BankManager {

    public enum DepositResult { SUCCESS, CAP_REACHED, NO_ITEMS, PARTIAL }
    public enum WithdrawResult { SUCCESS, NO_BALANCE, NO_SPACE }
    public enum UpgradeResult { SUCCESS, MAX_LEVEL, INSUFFICIENT_FUNDS, PLACEHOLDER_REQUIRED }
    public enum TransferResult { SUCCESS, INSUFFICIENT_FUNDS, LEVEL_REQUIRED, RECIPIENT_LEVEL_REQUIRED, PLAYER_NOT_FOUND, RECIPIENT_CAP_REACHED, TRANSFERS_DISABLED, SELF_TRANSFER }
    public enum SavingsTransferResult { SUCCESS, LEVEL_REQUIRED, INSUFFICIENT_FUNDS, CAP_REACHED }
    public record SavingsPushSummary(int completed, int partial, int blocked, long moved, long remaining) {
        public SavingsPushSummary add(SavingsPushSummary other) {
            return new SavingsPushSummary(
                    completed + other.completed,
                    partial + other.partial,
                    blocked + other.blocked,
                    moved + other.moved,
                    remaining + other.remaining
            );
        }
    }

    private final EmeraldVault plugin;
    // Accessed from the main thread and, via PlaceholderAPI, potentially async threads — keep concurrent.
    private final Map<UUID, BankAccount> cache = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> pendingNotifications = new ConcurrentHashMap<>();

    public BankManager(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    public BankAccount getAccount(Player player) {
        return cache.computeIfAbsent(player.getUniqueId(), uuid -> {
            plugin.getDatabase().createAccount(uuid, player.getName());
            BankAccount acc = plugin.getDatabase().getAccount(uuid);
            return acc;
        });
    }

    @SuppressWarnings("deprecation")
    public BankAccount getAccount(UUID uuid) {
        return cache.computeIfAbsent(uuid, u -> {
            BankAccount existing = plugin.getDatabase().getAccount(u);
            if (existing != null) return existing;
            OfflinePlayer op = plugin.getServer().getOfflinePlayer(u);
            if (op.hasPlayedBefore() || op.isOnline()) {
                String name = op.getName() != null ? op.getName() : "Unknown";
                plugin.getDatabase().createAccount(u, name);
                return plugin.getDatabase().getAccount(u);
            }
            return null;
        });
    }

    /**
     * Returns the in-memory account for this UUID if one is loaded, otherwise null.
     * Does not hit the database or create an entry. Used so background tasks operate on
     * the authoritative cached copy instead of a stale DB snapshot.
     */
    public BankAccount getCachedAccount(UUID uuid) {
        return cache.get(uuid);
    }

    public void saveAccount(BankAccount account) {
        plugin.getDatabase().saveAccount(account);
    }

    public void flushAccount(UUID uuid) {
        BankAccount acc = cache.get(uuid);
        if (acc != null) {
            saveAccount(acc);
            cache.remove(uuid);
        }
    }

    // --- Deposit ---

    public DepositResult deposit(Player player, long requestedAmount) {
        BankAccount account = getAccount(player);
        LevelConfig levelConfig = plugin.getConfigManager().getLevelConfig(account.getLevel());
        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        boolean requireVerified = plugin.getConfigManager().isBankVerifiedCurrencyEnabled();

        long inHand = ItemCounter.countInInventory(player, currency, plugin, requireVerified);
        if (inHand == 0) return DepositResult.NO_ITEMS;

        long space = levelConfig.getBankCap() - account.getBalance();
        if (space <= 0) return DepositResult.CAP_REACHED;

        long toDeposit = Math.min(Math.min(requestedAmount, inHand), space);
        ItemCounter.removeFromInventory(player, currency, toDeposit, plugin, requireVerified);
        account.setBalance(account.getBalance() + toDeposit);
        saveAccount(account);

        logTransaction(account.getPlayerUuid(), Transaction.Type.DEPOSIT, toDeposit, null);

        // PARTIAL only when the bank cap was the binding limit — i.e. the player both
        // requested and held more than the remaining space. A hand-limited deposit is a full success.
        boolean capLimited = space < requestedAmount && space < inHand;
        return capLimited ? DepositResult.PARTIAL : DepositResult.SUCCESS;
    }

    public long depositVirtual(Player player, long requestedAmount) {
        return depositVirtual(player, requestedAmount, true);
    }

    public long depositVirtual(Player player, long requestedAmount, boolean logTransaction) {
        if (requestedAmount <= 0) return 0;

        BankAccount account = getAccount(player);
        LevelConfig levelConfig = plugin.getConfigManager().getLevelConfig(account.getLevel());

        long space = levelConfig.getBankCap() - account.getBalance();
        if (space <= 0) return 0;

        long toDeposit = Math.min(requestedAmount, space);
        account.setBalance(account.getBalance() + toDeposit);
        saveAccount(account);

        if (logTransaction) {
            logTransaction(account.getPlayerUuid(), Transaction.Type.DEPOSIT, toDeposit, null);
        }
        return toDeposit;
    }

    public void logDepositTransaction(UUID uuid, long amount) {
        if (amount > 0) logTransaction(uuid, Transaction.Type.DEPOSIT, amount, null);
    }

    public void logWithdrawTransaction(UUID uuid, long amount) {
        if (amount > 0) logTransaction(uuid, Transaction.Type.WITHDRAW, amount, null);
    }

    // --- Withdraw ---

    public WithdrawResult withdraw(Player player, long requestedAmount) {
        BankAccount account = getAccount(player);
        Material currency = plugin.getConfigManager().getCurrencyMaterial();

        if (account.getBalance() <= 0) return WithdrawResult.NO_BALANCE;

        long toWithdraw = Math.min(requestedAmount, account.getBalance());
        boolean added = ItemCounter.addToInventory(player, currency, toWithdraw,
                plugin, plugin.getConfigManager().isBankVerifiedCurrencyEnabled());
        if (!added) return WithdrawResult.NO_SPACE;

        account.setBalance(account.getBalance() - toWithdraw);
        saveAccount(account);

        logTransaction(account.getPlayerUuid(), Transaction.Type.WITHDRAW, toWithdraw, null);
        return WithdrawResult.SUCCESS;
    }

    // --- Upgrade ---

    public UpgradeResult upgrade(Player player) {
        BankAccount account = getAccount(player);
        int nextLevel = account.getLevel() + 1;
        int maxLevel = plugin.getConfigManager().getMaxLevel();

        if (account.getLevel() >= maxLevel) return UpgradeResult.MAX_LEVEL;

        LevelConfig nextConfig = plugin.getConfigManager().getLevelConfig(nextLevel);
        long cost = nextConfig.getUpgradeCostEmeralds();
        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        boolean requireVerified = plugin.getConfigManager().isBankVerifiedCurrencyEnabled();
        boolean bankFirst = "BANK_FIRST".equals(plugin.getConfigManager().getUpgradeCostSource());

        if (!meetsLevelPlaceholderRequirement(player, nextConfig)) return UpgradeResult.PLACEHOLDER_REQUIRED;

        long bankBalance = account.getBalance();
        long handBalance = ItemCounter.countInInventory(player, currency, plugin, requireVerified);

        // Check total funds
        long total = bankFirst
                ? bankBalance + handBalance
                : handBalance + bankBalance;

        if (total < cost) return UpgradeResult.INSUFFICIENT_FUNDS;

        // Check special items if required
        for (Map.Entry<Material, Integer> entry : nextConfig.getUpgradeCostItems().entrySet()) {
            if (ItemCounter.countInInventory(player, entry.getKey()) < entry.getValue()) {
                return UpgradeResult.INSUFFICIENT_FUNDS;
            }
        }

        plugin.getInterestManager().settleAccount(account);

        // Deduct cost: bank first (or hand first)
        long remaining = cost;
        if (bankFirst) {
            long fromBank = Math.min(remaining, bankBalance);
            account.setBalance(bankBalance - fromBank);
            remaining -= fromBank;
            if (remaining > 0) {
                ItemCounter.removeFromInventory(player, currency, remaining, plugin, requireVerified);
            }
        } else {
            long fromHand = Math.min(remaining, handBalance);
            ItemCounter.removeFromInventory(player, currency, fromHand, plugin, requireVerified);
            remaining -= fromHand;
            if (remaining > 0) {
                account.setBalance(bankBalance - remaining);
            }
        }

        // Remove special items
        for (Map.Entry<Material, Integer> entry : nextConfig.getUpgradeCostItems().entrySet()) {
            ItemCounter.removeFromInventory(player, entry.getKey(), entry.getValue());
        }

        account.setLevel(nextLevel);
        saveAccount(account);
        return UpgradeResult.SUCCESS;
    }

    // --- Transfer ---

    @SuppressWarnings("deprecation")
    public TransferResult transfer(Player sender, UUID recipientUuid, long amount) {
        if (!plugin.getConfigManager().isTransfersEnabled()) return TransferResult.TRANSFERS_DISABLED;
        if (sender.getUniqueId().equals(recipientUuid)) return TransferResult.SELF_TRANSFER;

        BankAccount senderAccount = getAccount(sender);
        if (!sender.hasPermission("emeraldvault.bypass.transferlevel")
                && !plugin.getConfigManager().hasUnlock(senderAccount.getLevel(), "TRANSFERS")) {
            return TransferResult.LEVEL_REQUIRED;
        }
        if (senderAccount.getBalance() < amount) return TransferResult.INSUFFICIENT_FUNDS;

        BankAccount recipientAccount = getAccount(recipientUuid);
        if (recipientAccount == null) return TransferResult.PLAYER_NOT_FOUND;
        if (!plugin.getConfigManager().hasUnlock(recipientAccount.getLevel(), "TRANSFERS")) {
            return TransferResult.RECIPIENT_LEVEL_REQUIRED;
        }

        LevelConfig recipientConfig = plugin.getConfigManager().getLevelConfig(recipientAccount.getLevel());
        long recipientSpace = recipientConfig != null ? recipientConfig.getBankCap() - recipientAccount.getBalance() : 0;
        if (recipientSpace < amount) return TransferResult.RECIPIENT_CAP_REACHED;

        senderAccount.setBalance(senderAccount.getBalance() - amount);
        recipientAccount.setBalance(recipientAccount.getBalance() + amount);

        saveAccount(senderAccount);
        saveAccount(recipientAccount);

        String recipientName = plugin.getServer().getOfflinePlayer(recipientUuid).getName();
        logTransaction(senderAccount.getPlayerUuid(), Transaction.Type.TRANSFER_OUT, amount, recipientName);
        logTransaction(recipientUuid, Transaction.Type.TRANSFER_IN, amount, sender.getName());

        // Queue a join notification if the recipient is offline
        if (plugin.getServer().getPlayer(recipientUuid) == null) {
            String msg = plugin.getConfigManager().msg("transfer-received-offline")
                    .replace("{amount}", plugin.getConfigManager().formatAmount(amount))
                    .replace("{player}", sender.getName());
            pendingNotifications.computeIfAbsent(recipientUuid, k -> new ArrayList<>()).add(msg);
        }

        return TransferResult.SUCCESS;
    }

    private boolean meetsLevelPlaceholderRequirement(Player player, LevelConfig levelConfig) {
        if (levelConfig.getPlaceholderRequirements().isEmpty()) return true;
        if (plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) return false;

        for (Map.Entry<String, Double> requirement : levelConfig.getPlaceholderRequirements().entrySet()) {
            String value = PlaceholderAPI.setPlaceholders(player, requirement.getKey()).trim();
            try {
                if (Double.parseDouble(value) < requirement.getValue()) return false;
            } catch (NumberFormatException ex) {
                return false;
            }
        }
        return true;
    }

    // --- Interest Account ---

    public SavingsTransferResult depositToInterestAccount(Player player, long amount) {
        BankAccount account = getAccount(player);
        processDueSavingsTransfers(account);
        LevelConfig levelConfig = plugin.getConfigManager().getLevelConfig(account.getLevel());

        if (amount <= 0) return SavingsTransferResult.INSUFFICIENT_FUNDS;
        if (!plugin.getConfigManager().isInterestAccountEnabled()) return SavingsTransferResult.LEVEL_REQUIRED;
        if (!plugin.getConfigManager().hasUnlock(account.getLevel(), "INTEREST_ACCOUNT")) return SavingsTransferResult.LEVEL_REQUIRED;
        if (levelConfig == null) return SavingsTransferResult.CAP_REACHED;
        if (account.getBalance() < amount) return SavingsTransferResult.INSUFFICIENT_FUNDS;

        long cap = levelConfig.getInterestAccountCap();
        long pendingDeposits = getPendingSavingsAmount(account.getPlayerUuid(), PendingSavingsTransfer.Type.DEPOSIT);
        long space = cap - account.getInterestBalance() - pendingDeposits;
        if (space < amount) return SavingsTransferResult.CAP_REACHED;

        account.setBalance(account.getBalance() - amount);

        long now = System.currentTimeMillis() / 1000;
        long delaySeconds = plugin.getConfigManager().getInterestAccountDelaySeconds();
        if (delaySeconds <= 0) {
            Player onlinePlayer = plugin.getServer().getPlayer(account.getPlayerUuid());
            boolean online = onlinePlayer != null && plugin.getConfigManager().isWorldAllowed(onlinePlayer);
            plugin.getInterestManager().settleUntil(account, online, now);
            account.setInterestBalance(account.getInterestBalance() + amount);
        } else {
            plugin.getDatabase().addSavingsTransfer(new PendingSavingsTransfer(
                    account.getPlayerUuid(), PendingSavingsTransfer.Type.DEPOSIT, amount, now + delaySeconds, now
            ));
        }

        saveAccount(account);
        logTransaction(account.getPlayerUuid(), Transaction.Type.INTEREST_ACCOUNT_DEPOSIT, amount, null);
        return SavingsTransferResult.SUCCESS;
    }

    public SavingsTransferResult withdrawFromInterestAccount(Player player, long amount) {
        BankAccount account = getAccount(player);
        processDueSavingsTransfers(account);
        LevelConfig levelConfig = plugin.getConfigManager().getLevelConfig(account.getLevel());

        if (amount <= 0) return SavingsTransferResult.INSUFFICIENT_FUNDS;
        if (!plugin.getConfigManager().isInterestAccountEnabled()) return SavingsTransferResult.LEVEL_REQUIRED;
        if (!plugin.getConfigManager().hasUnlock(account.getLevel(), "INTEREST_ACCOUNT")) return SavingsTransferResult.LEVEL_REQUIRED;
        if (levelConfig == null) return SavingsTransferResult.CAP_REACHED;
        if (account.getInterestBalance() < amount) return SavingsTransferResult.INSUFFICIENT_FUNDS;

        long bankSpace = levelConfig.getBankCap() - account.getBalance();
        long pendingWithdrawals = getPendingSavingsAmount(account.getPlayerUuid(), PendingSavingsTransfer.Type.WITHDRAW);
        if (bankSpace - pendingWithdrawals < amount) return SavingsTransferResult.CAP_REACHED;

        plugin.getInterestManager().settleUntil(account, true, System.currentTimeMillis() / 1000);
        account.setInterestBalance(account.getInterestBalance() - amount);

        long now = System.currentTimeMillis() / 1000;
        long delaySeconds = plugin.getConfigManager().getInterestAccountDelaySeconds();
        if (delaySeconds <= 0) {
            account.setBalance(account.getBalance() + amount);
        } else {
            plugin.getDatabase().addSavingsTransfer(new PendingSavingsTransfer(
                    account.getPlayerUuid(), PendingSavingsTransfer.Type.WITHDRAW, amount, now + delaySeconds, now
            ));
        }

        saveAccount(account);
        logTransaction(account.getPlayerUuid(), Transaction.Type.INTEREST_ACCOUNT_WITHDRAW, amount, null);
        return SavingsTransferResult.SUCCESS;
    }

    /**
     * Maps a savings transfer failure to the appropriate player-facing message so callers
     * can explain *why* the operation failed instead of showing one generic line.
     */
    public String savingsFailureMessage(SavingsTransferResult result, boolean deposit) {
        return switch (result) {
            case LEVEL_REQUIRED -> plugin.getConfigManager().msg("savings-unavailable");
            case INSUFFICIENT_FUNDS -> plugin.getConfigManager().msg(
                    deposit ? "savings-deposit-insufficient" : "savings-withdraw-insufficient");
            case CAP_REACHED -> plugin.getConfigManager().msg(
                    deposit ? "savings-deposit-cap" : "savings-withdraw-bank-full");
            case SUCCESS -> plugin.getConfigManager().msg(
                    deposit ? "savings-deposit-success" : "savings-withdraw-success");
        };
    }

    public void processDueSavingsTransfers(Player player) {
        processDueSavingsTransfers(getAccount(player));
    }

    public void processDueSavingsTransfers(BankAccount account) {
        if (account == null) return;

        List<PendingSavingsTransfer> transfers = plugin.getDatabase().getSavingsTransfers(account.getPlayerUuid());
        if (transfers.isEmpty()) return;

        LevelConfig levelConfig = plugin.getConfigManager().getLevelConfig(account.getLevel());
        if (levelConfig == null) return;

        long now = System.currentTimeMillis() / 1000;
        boolean changed = false;

        for (PendingSavingsTransfer transfer : transfers) {
            if (transfer.getUnlockTime() > now) continue;

            if (transfer.getType() == PendingSavingsTransfer.Type.DEPOSIT) {
                long space = levelConfig.getInterestAccountCap() - account.getInterestBalance();
                long moved = Math.min(transfer.getAmount(), Math.max(0, space));
                if (moved <= 0) continue;

                boolean online = plugin.getServer().getPlayer(account.getPlayerUuid()) != null;
                plugin.getInterestManager().settleUntil(account, online, transfer.getUnlockTime());
                account.setInterestBalance(account.getInterestBalance() + moved);
                finishSavingsTransfer(transfer, moved);
                changed = true;
            } else {
                long space = levelConfig.getBankCap() - account.getBalance();
                long moved = Math.min(transfer.getAmount(), Math.max(0, space));
                if (moved <= 0) continue;

                account.setBalance(account.getBalance() + moved);
                finishSavingsTransfer(transfer, moved);
                changed = true;
            }
        }

        if (changed) saveAccount(account);
    }

    public List<PendingSavingsTransfer> getPendingSavingsTransfers(Player player) {
        processDueSavingsTransfers(player);
        return plugin.getDatabase().getSavingsTransfers(player.getUniqueId());
    }

    public long getPendingSavingsAmount(UUID uuid, PendingSavingsTransfer.Type type) {
        long total = 0;
        for (PendingSavingsTransfer transfer : plugin.getDatabase().getSavingsTransfers(uuid)) {
            if (transfer.getType() == type) total += transfer.getAmount();
        }
        return total;
    }

    public List<PendingSavingsTransfer> getRawPendingSavingsTransfers(UUID uuid) {
        return plugin.getDatabase().getSavingsTransfers(uuid);
    }

    public SavingsPushSummary pushPendingSavingsTransfer(UUID uuid, PendingSavingsTransfer transfer) {
        BankAccount account = getAccount(uuid);
        if (account == null || transfer == null) return new SavingsPushSummary(0, 0, 1, 0, 0);

        LevelConfig levelConfig = plugin.getConfigManager().getLevelConfig(account.getLevel());
        if (levelConfig == null) return new SavingsPushSummary(0, 0, 1, 0, transfer.getAmount());

        long moved;
        if (transfer.getType() == PendingSavingsTransfer.Type.DEPOSIT) {
            long space = levelConfig.getInterestAccountCap() - account.getInterestBalance();
            moved = Math.min(transfer.getAmount(), Math.max(0, space));
            if (moved <= 0) return new SavingsPushSummary(0, 0, 1, 0, transfer.getAmount());

            boolean online = plugin.getServer().getPlayer(account.getPlayerUuid()) != null;
            plugin.getInterestManager().settleUntil(account, online, System.currentTimeMillis() / 1000);
            account.setInterestBalance(account.getInterestBalance() + moved);
        } else {
            long space = levelConfig.getBankCap() - account.getBalance();
            moved = Math.min(transfer.getAmount(), Math.max(0, space));
            if (moved <= 0) return new SavingsPushSummary(0, 0, 1, 0, transfer.getAmount());

            account.setBalance(account.getBalance() + moved);
        }

        finishSavingsTransfer(transfer, moved);
        saveAccount(account);

        long remaining = transfer.getAmount() - moved;
        if (remaining > 0) return new SavingsPushSummary(0, 1, 0, moved, remaining);
        return new SavingsPushSummary(1, 0, 0, moved, 0);
    }

    public SavingsPushSummary pushAllPendingSavingsTransfers(UUID uuid) {
        SavingsPushSummary summary = new SavingsPushSummary(0, 0, 0, 0, 0);
        for (PendingSavingsTransfer transfer : getRawPendingSavingsTransfers(uuid)) {
            summary = summary.add(pushPendingSavingsTransfer(uuid, transfer));
        }
        return summary;
    }

    private void finishSavingsTransfer(PendingSavingsTransfer transfer, long moved) {
        long remaining = transfer.getAmount() - moved;
        if (remaining > 0) {
            plugin.getDatabase().updateSavingsTransferAmount(transfer.getId(), remaining);
        } else {
            plugin.getDatabase().deleteSavingsTransfer(transfer.getId());
        }
    }

    // --- Admin ---

    public void adminAdd(UUID uuid, long amount) {
        BankAccount acc = getAccount(uuid);
        if (acc == null) return;
        long newBalance = acc.getBalance() + amount;
        // Guard overflow: if addition wrapped negative, saturate at Long.MAX_VALUE
        if (amount > 0 && newBalance < acc.getBalance()) newBalance = Long.MAX_VALUE;
        acc.setBalance(newBalance);
        saveAccount(acc);
        logTransaction(uuid, Transaction.Type.ADMIN_ADD, amount, null);
    }

    public void adminAddSavings(UUID uuid, long amount) {
        BankAccount acc = getAccount(uuid);
        if (acc == null) return;
        plugin.getInterestManager().settleAccount(acc);
        long newBalance = acc.getInterestBalance() + amount;
        if (amount > 0 && newBalance < acc.getInterestBalance()) newBalance = Long.MAX_VALUE;
        acc.setInterestBalance(newBalance);
        saveAccount(acc);
        logTransaction(uuid, Transaction.Type.ADMIN_ADD, amount, null);
    }

    public void adminRemove(UUID uuid, long amount) {
        BankAccount acc = getAccount(uuid);
        if (acc == null) return;
        acc.setBalance(Math.max(0, acc.getBalance() - amount));
        saveAccount(acc);
        logTransaction(uuid, Transaction.Type.ADMIN_REMOVE, amount, null);
    }

    public void adminSet(UUID uuid, long amount) {
        BankAccount acc = getAccount(uuid);
        if (acc == null) return;
        acc.setBalance(amount);
        saveAccount(acc);
        logTransaction(uuid, Transaction.Type.ADMIN_SET, amount, null);
    }

    public void adminSetLevel(UUID uuid, int level) {
        BankAccount acc = getAccount(uuid);
        if (acc == null) return;
        plugin.getInterestManager().settleAccount(acc);
        acc.setLevel(level);
        saveAccount(acc);
    }

    public void resetAllAccountData() {
        cache.clear();
        pendingNotifications.clear();
        plugin.getDatabase().resetAllAccountData();
    }

    public void toggleAutoDeposit(Player player) {
        BankAccount acc = getAccount(player);
        acc.setAutoDepositEnabled(!acc.isAutoDepositEnabled());
        saveAccount(acc);
    }

    public void toggleBankFunded(Player player) {
        BankAccount acc = getAccount(player);
        acc.setBankFundedEnabled(!acc.isBankFundedEnabled());
        saveAccount(acc);
    }

    public List<String> drainPendingNotifications(UUID uuid) {
        List<String> msgs = pendingNotifications.remove(uuid);
        return msgs != null ? msgs : List.of();
    }

    public void queueNotification(UUID uuid, String message) {
        pendingNotifications.computeIfAbsent(uuid, k -> new ArrayList<>()).add(message);
    }

    private void logTransaction(UUID uuid, Transaction.Type type, long amount, String relatedPlayer) {
        plugin.getDatabase().logTransaction(
                new Transaction(uuid, type, amount, System.currentTimeMillis() / 1000, relatedPlayer)
        );
    }
}
