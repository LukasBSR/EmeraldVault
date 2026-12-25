package dev.lukasbsr.emeraldvault.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.LevelConfig;
import dev.lukasbsr.emeraldvault.util.ItemCounter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class PlaceholderHook extends PlaceholderExpansion {

    private final EmeraldVault plugin;

    public PlaceholderHook(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @Override public @NotNull String getIdentifier() { return "emv"; }
    @Override public @NotNull String getAuthor() { return "LukasBSR"; }
    @Override public @NotNull String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public @Nullable String onPlaceholderRequest(Player player, @NotNull String params) {
        if (player == null) return "";

        BankAccount account = plugin.getBankManager().getAccount(player);
        long hand = ItemCounter.countInInventory(player, plugin.getConfigManager().getCurrencyMaterial(),
                plugin, plugin.getConfigManager().isBankVerifiedCurrencyEnabled());
        long bank = account.getBalance();
        long savings = account.getInterestBalance();
        long total = bank + hand;
        LevelConfig levelConfig = plugin.getConfigManager().getLevelConfig(account.getLevel());
        long bankCap = levelConfig != null ? levelConfig.getBankCap() : 0;
        long savingsCap = levelConfig != null ? levelConfig.getInterestAccountCap() : 0;
        long nextInterestSeconds = plugin.getInterestManager().getSecondsUntilNextPayout();

        return switch (params) {
            case "balance" -> String.valueOf(bank);
            case "balance_formatted" -> formatFull(bank);
            case "balance_short" -> formatShort(bank);

            case "savings" -> String.valueOf(savings);
            case "savings_formatted" -> formatFull(savings);
            case "savings_short" -> formatShort(savings);

            case "hand" -> String.valueOf(hand);
            case "hand_formatted" -> formatFull(hand);
            case "hand_short" -> formatShort(hand);

            case "total" -> String.valueOf(total);
            case "total_formatted" -> formatFull(total);
            case "total_short" -> formatShort(total);

            case "bank_cap" -> String.valueOf(bankCap);
            case "bank_cap_formatted" -> formatFull(bankCap);
            case "bank_cap_short" -> formatShort(bankCap);

            case "savings_cap" -> String.valueOf(savingsCap);
            case "savings_cap_formatted" -> formatFull(savingsCap);
            case "savings_cap_short" -> formatShort(savingsCap);

            case "bank_level" -> String.valueOf(account.getLevel());
            case "bank_level_max" -> String.valueOf(plugin.getConfigManager().getMaxLevel());
            case "interest" -> {
                yield levelConfig != null ? levelConfig.getOnlineInterestRate() + "%" : "0%";
            }
            case "interest_offline" -> {
                yield levelConfig != null ? levelConfig.getOfflineInterestRate() + "%" : "0%";
            }
            case "next_interest" -> formatTime(nextInterestSeconds);
            case "next_interest_seconds" -> String.valueOf(nextInterestSeconds);
            case "auto_deposit" -> enabled(account.isAutoDepositEnabled());
            case "bank_funded_trades" -> enabled(account.isBankFundedEnabled());
            default -> null;
        };
    }

    private String formatFull(long amount) {
        return plugin.getConfigManager().formatNumber(amount);
    }

    private String formatShort(long amount) {
        return plugin.getConfigManager().formatCompactNumber(amount);
    }

    private String enabled(boolean value) {
        return value ? "enabled" : "disabled";
    }

    private String formatTime(long seconds) {
        if (seconds <= 0) return "0 s";
        long d = seconds / 86400;
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        if (d > 0) return d + " d";
        if (h > 0) return h + " h";
        if (m > 0) return m + " m";
        return s + " s";
    }
}
