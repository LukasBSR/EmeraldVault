package dev.lukasbsr.emeraldvault.commands;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.bank.BankManager;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.LevelConfig;
import dev.lukasbsr.emeraldvault.model.PendingSavingsTransfer;
import dev.lukasbsr.emeraldvault.model.TransactionStorageStats;
import dev.lukasbsr.emeraldvault.util.AmountParser;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

public class EmeraldVaultCommand implements CommandExecutor, TabCompleter {

    private final EmeraldVault plugin;

    public EmeraldVaultCommand(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("emeraldvault.admin")) {
            sender.sendMessage(plugin.getConfigManager().msg("no-permission"));
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender, label);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "info" -> handleInfo(sender, args);
            case "reload" -> {
                plugin.reloadRuntime();
                if (plugin.getConfigManager().hasValidationWarnings()) {
                    sender.sendMessage(plugin.getConfigManager().prefix() + "§cConfig error.");
                } else {
                    sender.sendMessage(plugin.getConfigManager().prefix() + "§aConfig reloaded.");
                }
            }
            case "add", "remove", "set" -> adminBalanceOp(sender, label, args, args[0].toLowerCase(Locale.ROOT));
            case "level" -> handleLevel(sender, label, args);
            case "addall" -> handleAddAll(sender, label, args);
            case "removeall" -> handleRemoveAll(sender, label, args);
            case "resetall" -> handleResetAll(sender, label, args);
            case "db" -> handleDatabase(sender, label, args);
            case "savings" -> handleSavings(sender, label, args);
            default -> sender.sendMessage(plugin.getConfigManager().prefix() + "§7Unknown admin subcommand. Use §6/" + label + " help§7.");
        }
        return true;
    }

    private void sendHelp(CommandSender sender, String label) {
        sender.sendMessage("§8§m                                        ");
        sender.sendMessage("  §6§l✦ §a§lEmerald§6§lVault §c§lAdmin");
        sender.sendMessage("§8§m                                        ");
        sender.sendMessage("§c/" + label + " reload §7» §fReload config");
        sender.sendMessage("§c/" + label + " info §7[player] §7» §fView plugin or account info");
        sender.sendMessage("§c/" + label + " add §7<player> <bank|savings> <amount> §7» §fAdd funds");
        sender.sendMessage("§c/" + label + " remove §7<player> <amount> §7» §fRemove from balance");
        sender.sendMessage("§c/" + label + " set §7<player> <amount> §7» §fSet balance");
        sender.sendMessage("§c/" + label + " level §7<player> <level> §7» §fSet bank level");
        sender.sendMessage("§c/" + label + " addall §7<amount> §7» §fAdd to all accounts");
        sender.sendMessage("§c/" + label + " removeall §7<amount> §7» §fRemove from all accounts");
        sender.sendMessage("§c/" + label + " resetall §7PASSWORD §7» §fReset all player data");
        sender.sendMessage("§c/" + label + " db §7» §fShow transaction storage");
        sender.sendMessage("§c/" + label + " db user §7<player> §7» §fShow user transaction storage");
        sender.sendMessage("§c/" + label + " db prune §7<player> §7» §fClear hidden old transactions");
        sender.sendMessage("§c/" + label + " savings list §7<player> §7» §fList pending savings transfers");
        sender.sendMessage("§c/" + label + " savings push §7<player> <number|all> §7» §fPush pending savings");
        sender.sendMessage("§c/" + label + " savings pushall §7» §fPush all pending savings");
        sender.sendMessage("§8§m                                        ");
    }

    private void handleInfo(CommandSender sender, String[] args) {
        if (args.length >= 2) {
            OfflinePlayer target = getTarget(args[1]);
            if (target == null) { sender.sendMessage(plugin.getConfigManager().msg("player-not-found")); return; }
            BankAccount acc = plugin.getBankManager().getAccount(target.getUniqueId());
            if (acc == null) { sender.sendMessage("§cNo account found for that player."); return; }
            LevelConfig lvlCfg = plugin.getConfigManager().getLevelConfig(acc.getLevel());
            long cap = lvlCfg != null ? lvlCfg.getBankCap() : 0;
            long sCap = lvlCfg != null ? lvlCfg.getInterestAccountCap() : 0;
            sender.sendMessage("§8§m                                        ");
            sender.sendMessage("  §6§l✦ §fAccount: §a" + target.getName());
            sender.sendMessage("  §8▸ §7Level: §5" + acc.getLevel() + " §8/ §8" + plugin.getConfigManager().getMaxLevel());
            sender.sendMessage("  §8▸ §7Balance: §a" + plugin.getConfigManager().formatAmount(acc.getBalance())
                    + " §8/ §8" + plugin.getConfigManager().formatCompactNumber(cap));
            sender.sendMessage("  §8▸ §7Savings: " + (sCap > 0
                    ? "§6" + plugin.getConfigManager().formatAmount(acc.getInterestBalance()) + " §8/ §8" + plugin.getConfigManager().formatCompactNumber(sCap)
                    : "§cLocked"));
            sender.sendMessage("  §8▸ §7Auto-deposit: " + (acc.isAutoDepositEnabled() ? "§aEnabled" : "§cDisabled"));
            sender.sendMessage("  §8▸ §7Bank-funded trades: " + (acc.isBankFundedEnabled() ? "§aEnabled" : "§cDisabled"));
            sender.sendMessage("§8§m                                        ");
            return;
        }

        sender.sendMessage("§8§m                                        ");
        sender.sendMessage("     §6§l✦ §a§lEmerald§6§lVault");
        sender.sendMessage("  §8▸ §7Version: §av" + plugin.getDescription().getVersion().replaceFirst("(?i)-SNAPSHOT$", ""));
        sender.sendMessage("  §8▸ §7Made by: §b§lCansix");
        sender.sendMessage("§8§m                                        ");
    }

    private void handleLevel(CommandSender sender, String label, String[] args) {
        if (args.length < 3) { sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " level <player> <level>"); return; }
        OfflinePlayer target = getTarget(args[1]);
        if (target == null) { sender.sendMessage(plugin.getConfigManager().msg("player-not-found")); return; }
        int level = parseInt(args[2]);
        if (level < 1 || level > plugin.getConfigManager().getMaxLevel()) {
            sender.sendMessage(plugin.getConfigManager().prefix() + "§7Invalid level."); return;
        }
        plugin.getBankManager().adminSetLevel(target.getUniqueId(), level);
        sender.sendMessage(plugin.getConfigManager().prefix() + "§7Set §6" + target.getName() + "§7's level to §5" + level + "§7.");
    }

    private void handleAddAll(CommandSender sender, String label, String[] args) {
        if (args.length < 2) { sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " addall <amount>"); return; }
        long amount = AmountParser.parse(args[1], Long.MAX_VALUE);
        if (amount <= 0) { sender.sendMessage(plugin.getConfigManager().msg("invalid-amount")); return; }
        plugin.getDatabase().getTopBalances(Integer.MAX_VALUE)
                .forEach(acc -> plugin.getBankManager().adminAdd(acc.getPlayerUuid(), amount));
        sender.sendMessage(plugin.getConfigManager().prefix() + "§7Added §a" + plugin.getConfigManager().formatAmount(amount) + " §7to all accounts.");
    }

    private void handleRemoveAll(CommandSender sender, String label, String[] args) {
        if (args.length < 2) { sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " removeall <amount>"); return; }
        long amount = AmountParser.parse(args[1], Long.MAX_VALUE);
        if (amount <= 0) { sender.sendMessage(plugin.getConfigManager().msg("invalid-amount")); return; }
        long[] totalRemoved = {0};
        plugin.getDatabase().getTopBalances(Integer.MAX_VALUE).forEach(acc -> {
            long actual = Math.min(amount, acc.getBalance());
            plugin.getBankManager().adminRemove(acc.getPlayerUuid(), amount);
            totalRemoved[0] += actual;
        });
        sender.sendMessage(plugin.getConfigManager().prefix() + "§7Removed §a" + plugin.getConfigManager().formatAmount(totalRemoved[0]) + " §7across all accounts.");
    }

    private void handleResetAll(CommandSender sender, String label, String[] args) {
        String password = plugin.getConfigManager().getResetAllPassword();
        if (args.length < 2 || !args[1].equals(password)) {
            sender.sendMessage(plugin.getConfigManager().prefix() + "§cThis will reset all player bank data.");
            sender.sendMessage(plugin.getConfigManager().prefix() + "§7Run §6/" + label + " resetall PASSWORD §7using the password set in §6config.yml§7.");
            return;
        }
        plugin.getBankManager().resetAllAccountData();
        sender.sendMessage(plugin.getConfigManager().prefix() + "§7All player bank data has been reset.");
    }

    private void handleDatabase(CommandSender sender, String label, String[] args) {
        if (args.length == 1) {
            TransactionStorageStats stats = plugin.getDatabase().getTransactionStorageStats();
            int visible = visibleTransactionCount();
            sender.sendMessage(plugin.getConfigManager().prefix() + "§7Transactions: §a" + stats.transactionCount()
                    + " §8| §7Estimated size: §a" + formatBytes(stats.estimatedBytes())
                    + " §8| §7Visible per player: §a" + visible);
            return;
        }

        if (args[1].equalsIgnoreCase("user")) {
            if (args.length < 3) { sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " db user <player>"); return; }
            OfflinePlayer target = getTarget(args[2]);
            if (target == null) { sender.sendMessage(plugin.getConfigManager().msg("player-not-found")); return; }
            TransactionStorageStats stats = plugin.getDatabase().getTransactionStorageStats(target.getUniqueId());
            long hidden = Math.max(0, stats.transactionCount() - visibleTransactionCount());
            sender.sendMessage(plugin.getConfigManager().prefix() + "§6" + target.getName()
                    + " §7transactions: §a" + stats.transactionCount()
                    + " §8| §7hidden old: §a" + hidden
                    + " §8| §7estimated size: §a" + formatBytes(stats.estimatedBytes()));
            return;
        }

        if (args[1].equalsIgnoreCase("prune")) {
            if (args.length < 3) { sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " db prune <player>"); return; }
            OfflinePlayer target = getTarget(args[2]);
            if (target == null) { sender.sendMessage(plugin.getConfigManager().msg("player-not-found")); return; }
            int keep = visibleTransactionCount();
            long removed = plugin.getDatabase().pruneOldTransactions(target.getUniqueId(), keep);
            sender.sendMessage(plugin.getConfigManager().prefix() + "§7Removed §a" + removed
                    + " §7hidden transactions for §6" + target.getName() + "§7. Kept newest §a" + keep + "§7.");
            return;
        }

        sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " db [user|prune] <player>");
    }

    private void handleSavings(CommandSender sender, String label, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " savings <list|push|pushall>");
            return;
        }

        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("list")) {
            if (args.length < 3) {
                sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " savings list <player>");
                return;
            }
            OfflinePlayer target = getTarget(args[2]);
            if (target == null) { sender.sendMessage(plugin.getConfigManager().msg("player-not-found")); return; }
            List<PendingSavingsTransfer> transfers = plugin.getBankManager().getRawPendingSavingsTransfers(target.getUniqueId());
            if (transfers.isEmpty()) {
                sender.sendMessage(plugin.getConfigManager().prefix() + "§7No pending savings transfers for §6" + target.getName() + "§7.");
                return;
            }

            sender.sendMessage("§8§m                                        ");
            sender.sendMessage("  §6§l✦ §fPending savings: §6" + target.getName());
            long now = System.currentTimeMillis() / 1000;
            for (int i = 0; i < transfers.size(); i++) {
                PendingSavingsTransfer transfer = transfers.get(i);
                sender.sendMessage("  §e[" + (i + 1) + "] " + formatPendingTransfer(transfer, now));
            }
            sender.sendMessage("§8§m                                        ");
            return;
        }

        if (action.equals("push")) {
            if (args.length < 4) {
                sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " savings push <player> <number|all>");
                return;
            }
            OfflinePlayer target = getTarget(args[2]);
            if (target == null) { sender.sendMessage(plugin.getConfigManager().msg("player-not-found")); return; }
            List<PendingSavingsTransfer> transfers = plugin.getBankManager().getRawPendingSavingsTransfers(target.getUniqueId());
            if (transfers.isEmpty()) {
                sender.sendMessage(plugin.getConfigManager().prefix() + "§7No pending savings transfers for §6" + target.getName() + "§7.");
                return;
            }

            BankManager.SavingsPushSummary summary;
            if (args[3].equalsIgnoreCase("all")) {
                summary = plugin.getBankManager().pushAllPendingSavingsTransfers(target.getUniqueId());
            } else {
                int index = parseInt(args[3]);
                if (index < 1 || index > transfers.size()) {
                    sender.sendMessage(plugin.getConfigManager().prefix() + "§7Choose a transfer from §61 §7to §6" + transfers.size() + "§7, or use §6all§7.");
                    return;
                }
                summary = plugin.getBankManager().pushPendingSavingsTransfer(target.getUniqueId(), transfers.get(index - 1));
            }
            sendSavingsPushSummary(sender, target.getName(), summary);
            notifySavingsPushed(target, summary);
            return;
        }

        if (action.equals("pushall")) {
            BankManager.SavingsPushSummary total = new BankManager.SavingsPushSummary(0, 0, 0, 0, 0);
            int players = 0;
            for (BankAccount account : plugin.getDatabase().getTopBalances(Integer.MAX_VALUE)) {
                BankManager.SavingsPushSummary summary = plugin.getBankManager().pushAllPendingSavingsTransfers(account.getPlayerUuid());
                if (summary.completed() + summary.partial() + summary.blocked() > 0) {
                    players++;
                    total = total.add(summary);
                    OfflinePlayer target = plugin.getServer().getOfflinePlayer(account.getPlayerUuid());
                    notifySavingsPushed(target, summary);
                }
            }
            sender.sendMessage(plugin.getConfigManager().prefix() + "§7Pushed pending savings for §6" + players
                    + " §7players: §a" + plugin.getConfigManager().formatAmount(total.moved())
                    + " §8| §7done §a" + total.completed()
                    + " §8| §7partial §e" + total.partial()
                    + " §8| §7blocked §c" + total.blocked() + "§7.");
            return;
        }

        sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " savings <list|push|pushall>");
    }

    private String formatPendingTransfer(PendingSavingsTransfer transfer, long now) {
        boolean deposit = transfer.getType() == PendingSavingsTransfer.Type.DEPOSIT;
        String arrow = deposit ? "§a→" : "§c←";
        String type = deposit ? "§6deposit" : "§bwithdraw";
        long remaining = transfer.getUnlockTime() - now;
        String time = remaining <= 0 ? "§dready" : "§8in §d" + formatTime(remaining);
        return arrow + " " + (deposit ? "§6" : "§b")
                + plugin.getConfigManager().formatCompactAmount(transfer.getAmount())
                + " §8| " + type + " §8| " + time;
    }

    private void sendSavingsPushSummary(CommandSender sender, String name, BankManager.SavingsPushSummary summary) {
        sender.sendMessage(plugin.getConfigManager().prefix() + "§7Pushed pending savings for §6" + name
                + "§7: §a" + plugin.getConfigManager().formatAmount(summary.moved())
                + " §8| §7done §a" + summary.completed()
                + " §8| §7partial §e" + summary.partial()
                + " §8| §7blocked §c" + summary.blocked() + "§7.");
    }

    private void notifySavingsPushed(OfflinePlayer target, BankManager.SavingsPushSummary summary) {
        if (summary.moved() <= 0 || !(target instanceof Player player) || !player.isOnline()) return;
        player.sendMessage(plugin.getConfigManager().prefix() + "§7An admin pushed §a"
                + plugin.getConfigManager().formatAmount(summary.moved()) + " §7from your pending savings transfers.");
    }

    private int visibleTransactionCount() {
        return plugin.getConfigManager().getTransactionHistoryPages() * 28;
    }

    private void adminBalanceOp(CommandSender sender, String label, String[] args, String op) {
        if (op.equals("add")) {
            adminAddOp(sender, label, args);
            return;
        }

        if (args.length < 3) { sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " " + op + " <player> <amount>"); return; }
        OfflinePlayer target = getTarget(args[1]);
        if (target == null) { sender.sendMessage(plugin.getConfigManager().msg("player-not-found")); return; }

        BankAccount targetAcc = plugin.getBankManager().getAccount(target.getUniqueId());
        long max = (op.equals("remove") && targetAcc != null) ? targetAcc.getBalance() : Long.MAX_VALUE;
        long amount = AmountParser.parse(args[2], max);
        if (amount <= 0) { sender.sendMessage(plugin.getConfigManager().msg("invalid-amount")); return; }

        switch (op) {
            case "remove" -> { plugin.getBankManager().adminRemove(target.getUniqueId(), amount);
                sender.sendMessage(plugin.getConfigManager().prefix() + "§7Removed §a" + plugin.getConfigManager().formatAmount(amount) + " §7from §6" + target.getName() + "§7."); }
            case "set" -> { plugin.getBankManager().adminSet(target.getUniqueId(), amount);
                sender.sendMessage(plugin.getConfigManager().prefix() + "§7Set §6" + target.getName() + "§7's balance to §a" + plugin.getConfigManager().formatAmount(amount) + "§7."); }
        }
    }

    private void adminAddOp(CommandSender sender, String label, String[] args) {
        if (args.length < 4) {
            sender.sendMessage(plugin.getConfigManager().prefix() + "§7Usage: §6/" + label + " add <player> <bank|savings> <amount>");
            return;
        }

        OfflinePlayer target = getTarget(args[1]);
        if (target == null) { sender.sendMessage(plugin.getConfigManager().msg("player-not-found")); return; }

        String accountType = args[2].toLowerCase(Locale.ROOT);
        if (!accountType.equals("bank") && !accountType.equals("savings")) {
            sender.sendMessage(plugin.getConfigManager().prefix() + "§7Choose §6bank §7or §6savings§7.");
            return;
        }

        BankAccount targetAcc = plugin.getBankManager().getAccount(target.getUniqueId());
        if (accountType.equals("savings") && !hasSavingsUnlocked(targetAcc)) {
            sender.sendMessage(plugin.getConfigManager().prefix() + "§6" + target.getName() + " §7has not unlocked §6savings§7.");
            return;
        }

        long amount = AmountParser.parse(args[3], Long.MAX_VALUE);
        if (amount <= 0) { sender.sendMessage(plugin.getConfigManager().msg("invalid-amount")); return; }

        if (accountType.equals("savings")) {
            plugin.getBankManager().adminAddSavings(target.getUniqueId(), amount);
            sender.sendMessage(plugin.getConfigManager().prefix() + "§7Added §a"
                    + plugin.getConfigManager().formatAmount(amount) + " §7to §6" + target.getName() + "§7's §6savings§7.");
        } else {
            plugin.getBankManager().adminAdd(target.getUniqueId(), amount);
            sender.sendMessage(plugin.getConfigManager().prefix() + "§7Added §a"
                    + plugin.getConfigManager().formatAmount(amount) + " §7to §6" + target.getName() + "§7's §abank§7.");
        }
    }

    private boolean hasSavingsUnlocked(BankAccount account) {
        return account != null
                && plugin.getConfigManager().isInterestAccountEnabled()
                && plugin.getConfigManager().hasUnlock(account.getLevel(), "INTEREST_ACCOUNT");
    }

    @SuppressWarnings("deprecation")
    private OfflinePlayer getTarget(String name) {
        OfflinePlayer player = plugin.getServer().getOfflinePlayer(name);
        return (player.hasPlayedBefore() || player.isOnline()) ? player : null;
    }

    private int parseInt(String value) {
        try { return Integer.parseInt(value); } catch (NumberFormatException ex) { return -1; }
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb);
        return String.format(Locale.US, "%.2f MB", kb / 1024.0);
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

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("emeraldvault.admin")) return List.of();

        if (args.length == 1) {
            return filter(List.of("help", "info", "reload", "add", "remove", "set", "level",
                    "addall", "removeall", "resetall", "db", "savings"), args[0]);
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            if (List.of("add", "remove", "set", "level", "info").contains(sub)) return filterAllPlayers(args[1]);
            if (sub.equals("resetall")) return List.of();
            if (sub.equals("db")) return filter(List.of("user", "prune"), args[1]);
            if (sub.equals("savings")) return filter(List.of("list", "push", "pushall"), args[1]);
        }

        if (args.length == 3) {
            if (sub.equals("add")) {
                OfflinePlayer target = getTarget(args[1]);
                return filter(addTargetsFor(target), args[2]);
            }
            if (sub.equals("level")) {
                int max = plugin.getConfigManager().getMaxLevel();
                List<String> levels = new ArrayList<>();
                for (int i = 1; i <= max; i++) levels.add(String.valueOf(i));
                return filter(levels, args[2]);
            }
            if (sub.equals("db") && List.of("user", "prune").contains(args[1].toLowerCase(Locale.ROOT))) {
                return filterAllPlayers(args[2]);
            }
            if (sub.equals("savings")
                    && List.of("list", "push").contains(args[1].toLowerCase(Locale.ROOT))) {
                return filterAllPlayers(args[2]);
            }
        }

        if (args.length == 4 && sub.equals("savings")
                && args[1].equalsIgnoreCase("push")) {
            OfflinePlayer target = getTarget(args[2]);
            if (target == null) return List.of("all");
            List<String> options = new ArrayList<>();
            options.add("all");
            int count = plugin.getBankManager().getRawPendingSavingsTransfers(target.getUniqueId()).size();
            for (int i = 1; i <= count; i++) options.add(String.valueOf(i));
            return filter(options, args[3]);
        }

        return List.of();
    }

    private List<String> addTargetsFor(OfflinePlayer target) {
        if (target == null) return List.of("bank");
        BankAccount account = plugin.getBankManager().getAccount(target.getUniqueId());
        if (hasSavingsUnlocked(account)) return List.of("bank", "savings");
        return List.of("bank");
    }

    private List<String> filter(List<String> options, String partial) {
        return options.stream()
                .filter(option -> option.toLowerCase(Locale.ROOT).startsWith(partial.toLowerCase(Locale.ROOT)))
                .collect(Collectors.toList());
    }

    @SuppressWarnings("deprecation")
    private List<String> filterAllPlayers(String partial) {
        String low = partial.toLowerCase(Locale.ROOT);
        List<String> names = new ArrayList<>();
        for (OfflinePlayer op : plugin.getServer().getOfflinePlayers()) {
            if ((op.hasPlayedBefore() || op.isOnline()) && op.getName() != null
                    && op.getName().toLowerCase(Locale.ROOT).startsWith(low)) {
                names.add(op.getName());
            }
        }
        return names;
    }
}
