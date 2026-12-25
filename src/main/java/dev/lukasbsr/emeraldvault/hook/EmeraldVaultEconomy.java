package dev.lukasbsr.emeraldvault.hook;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;

import java.util.List;

public class EmeraldVaultEconomy implements Economy {

    private final EmeraldVault plugin;

    public EmeraldVaultEconomy(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @Override public boolean isEnabled() { return plugin.isEnabled(); }
    @Override public String getName() { return "EmeraldVault"; }
    @Override public boolean hasBankSupport() { return false; }
    @Override public int fractionalDigits() { return 0; }
    @Override public String format(double amount) { return plugin.getConfigManager().formatAmount(toLong(amount)); }
    @Override public String currencyNamePlural() { return plugin.getConfigManager().getCurrencySymbol(); }
    @Override public String currencyNameSingular() { return plugin.getConfigManager().getCurrencySymbol(); }

    @Override public boolean hasAccount(String playerName) { return account(playerName) != null; }
    @Override public boolean hasAccount(OfflinePlayer player) { return account(player) != null; }
    @Override public boolean hasAccount(String playerName, String worldName) { return plugin.getConfigManager().isWorldAllowed(worldName) && hasAccount(playerName); }
    @Override public boolean hasAccount(OfflinePlayer player, String worldName) { return plugin.getConfigManager().isWorldAllowed(worldName) && hasAccount(player); }

    @Override public double getBalance(String playerName) { return balance(account(playerName)); }
    @Override public double getBalance(OfflinePlayer player) { return balance(account(player)); }
    @Override public double getBalance(String playerName, String worldName) { return plugin.getConfigManager().isWorldAllowed(worldName) ? getBalance(playerName) : 0; }
    @Override public double getBalance(OfflinePlayer player, String worldName) { return plugin.getConfigManager().isWorldAllowed(worldName) ? getBalance(player) : 0; }

    @Override public boolean has(String playerName, double amount) { return getBalance(playerName) >= amount; }
    @Override public boolean has(OfflinePlayer player, double amount) { return getBalance(player) >= amount; }
    @Override public boolean has(String playerName, String worldName, double amount) { return plugin.getConfigManager().isWorldAllowed(worldName) && has(playerName, amount); }
    @Override public boolean has(OfflinePlayer player, String worldName, double amount) { return plugin.getConfigManager().isWorldAllowed(worldName) && has(player, amount); }

    @Override public EconomyResponse withdrawPlayer(String playerName, double amount) { return withdraw(account(playerName), amount); }
    @Override public EconomyResponse withdrawPlayer(OfflinePlayer player, double amount) { return withdraw(account(player), amount); }
    @Override public EconomyResponse withdrawPlayer(String playerName, String worldName, double amount) {
        return plugin.getConfigManager().isWorldAllowed(worldName) ? withdrawPlayer(playerName, amount) : failure(amount, 0, "EmeraldVault is disabled in this world");
    }
    @Override public EconomyResponse withdrawPlayer(OfflinePlayer player, String worldName, double amount) {
        return plugin.getConfigManager().isWorldAllowed(worldName) ? withdrawPlayer(player, amount) : failure(amount, 0, "EmeraldVault is disabled in this world");
    }

    @Override public EconomyResponse depositPlayer(String playerName, double amount) { return deposit(account(playerName), amount); }
    @Override public EconomyResponse depositPlayer(OfflinePlayer player, double amount) { return deposit(account(player), amount); }
    @Override public EconomyResponse depositPlayer(String playerName, String worldName, double amount) {
        return plugin.getConfigManager().isWorldAllowed(worldName) ? depositPlayer(playerName, amount) : failure(amount, 0, "EmeraldVault is disabled in this world");
    }
    @Override public EconomyResponse depositPlayer(OfflinePlayer player, String worldName, double amount) {
        return plugin.getConfigManager().isWorldAllowed(worldName) ? depositPlayer(player, amount) : failure(amount, 0, "EmeraldVault is disabled in this world");
    }

    @Override public EconomyResponse createBank(String name, String player) { return notSupported(); }
    @Override public EconomyResponse createBank(String name, OfflinePlayer player) { return notSupported(); }
    @Override public EconomyResponse deleteBank(String name) { return notSupported(); }
    @Override public EconomyResponse bankBalance(String name) { return notSupported(); }
    @Override public EconomyResponse bankHas(String name, double amount) { return notSupported(); }
    @Override public EconomyResponse bankWithdraw(String name, double amount) { return notSupported(); }
    @Override public EconomyResponse bankDeposit(String name, double amount) { return notSupported(); }
    @Override public EconomyResponse isBankOwner(String name, String playerName) { return notSupported(); }
    @Override public EconomyResponse isBankOwner(String name, OfflinePlayer player) { return notSupported(); }
    @Override public EconomyResponse isBankMember(String name, String playerName) { return notSupported(); }
    @Override public EconomyResponse isBankMember(String name, OfflinePlayer player) { return notSupported(); }
    @Override public List<String> getBanks() { return List.of(); }

    @Override public boolean createPlayerAccount(String playerName) { return account(playerName) != null; }
    @Override public boolean createPlayerAccount(OfflinePlayer player) { return account(player) != null; }
    @Override public boolean createPlayerAccount(String playerName, String worldName) { return plugin.getConfigManager().isWorldAllowed(worldName) && createPlayerAccount(playerName); }
    @Override public boolean createPlayerAccount(OfflinePlayer player, String worldName) { return plugin.getConfigManager().isWorldAllowed(worldName) && createPlayerAccount(player); }

    @SuppressWarnings("deprecation")
    private BankAccount account(String playerName) {
        return account(plugin.getServer().getOfflinePlayer(playerName));
    }

    private BankAccount account(OfflinePlayer player) {
        if (player == null || (!player.hasPlayedBefore() && !player.isOnline())) return null;
        if (player.isOnline() && player.getPlayer() != null) {
            if (!plugin.getConfigManager().isWorldAllowed(player.getPlayer())) return null;
            return plugin.getBankManager().getAccount(player.getPlayer());
        }
        return plugin.getBankManager().getAccount(player.getUniqueId());
    }

    private double balance(BankAccount account) {
        return account != null ? account.getBalance() : 0;
    }

    private EconomyResponse deposit(BankAccount account, double amount) {
        if (account == null) return failure(amount, 0, "Account not found");
        if (amount < 0) return failure(amount, account.getBalance(), "Amount must be positive");
        long moved = toLong(amount);
        if (moved <= 0) return failure(amount, account.getBalance(), "Amount must be positive");
        account.setBalance(saturatingAdd(account.getBalance(), moved));
        plugin.getBankManager().saveAccount(account);
        plugin.getBankManager().logDepositTransaction(account.getPlayerUuid(), moved);
        return success(moved, account.getBalance());
    }

    private EconomyResponse withdraw(BankAccount account, double amount) {
        if (account == null) return failure(amount, 0, "Account not found");
        if (amount < 0) return failure(amount, account.getBalance(), "Amount must be positive");
        long moved = toLong(amount);
        if (moved <= 0) return failure(amount, account.getBalance(), "Amount must be positive");
        if (account.getBalance() < moved) return failure(moved, account.getBalance(), "Insufficient funds");
        account.setBalance(account.getBalance() - moved);
        plugin.getBankManager().saveAccount(account);
        plugin.getBankManager().logWithdrawTransaction(account.getPlayerUuid(), moved);
        return success(moved, account.getBalance());
    }

    private long toLong(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0) return 0;
        return (long) Math.floor(amount);
    }

    private long saturatingAdd(long balance, long amount) {
        long result = balance + amount;
        return amount > 0 && result < balance ? Long.MAX_VALUE : result;
    }

    private EconomyResponse success(double amount, double balance) {
        return new EconomyResponse(amount, balance, EconomyResponse.ResponseType.SUCCESS, null);
    }

    private EconomyResponse failure(double amount, double balance, String message) {
        return new EconomyResponse(amount, balance, EconomyResponse.ResponseType.FAILURE, message);
    }

    private EconomyResponse notSupported() {
        return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, "Banks are not supported");
    }
}
