package dev.lukasbsr.emeraldvault.commands;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.bank.BankManager;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.LevelConfig;
import dev.lukasbsr.emeraldvault.util.AmountParser;
import dev.lukasbsr.emeraldvault.util.Sounds;
import dev.lukasbsr.emeraldvault.util.WorldAccess;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class TransferCommand implements CommandExecutor, TabCompleter {

    private final EmeraldVault plugin;

    public TransferCommand(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Player only.");
            return true;
        }
        if (!WorldAccess.check(plugin, player)) return true;

        if (args.length < 2) {
            player.sendMessage("§7Usage: §6/pay <player> <amount>");
            return true;
        }

        BankAccount senderAccount = plugin.getBankManager().getAccount(player);
        long amount = AmountParser.parse(args[1], senderAccount.getBalance());
        if (amount <= 0) {
            player.sendMessage(plugin.getConfigManager().msg("invalid-amount"));
            return true;
        }

        @SuppressWarnings("deprecation")
        OfflinePlayer target = plugin.getServer().getOfflinePlayer(args[0]);
        if (!target.hasPlayedBefore() && !target.isOnline()) {
            player.sendMessage(plugin.getConfigManager().msg("player-not-found"));
            return true;
        }

        BankManager.TransferResult result = plugin.getBankManager().transfer(player, target.getUniqueId(), amount);

        switch (result) {
            case SUCCESS -> {
                Sounds.transfer(player);
                String fmtAmount = plugin.getConfigManager().formatAmount(amount);
                player.sendMessage(plugin.getConfigManager().msg("transfer-success")
                        .replace("{amount}", fmtAmount)
                        .replace("{player}", target.getName()));

                Player onlineTarget = target.getPlayer();
                if (onlineTarget != null) {
                    onlineTarget.sendMessage(plugin.getConfigManager().msg("transfer-received")
                            .replace("{amount}", fmtAmount)
                            .replace("{player}", player.getName()));
                }
            }
            case INSUFFICIENT_FUNDS -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("withdraw-no-balance")); }
            case LEVEL_REQUIRED -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("transfer-level-required")); }
            case RECIPIENT_LEVEL_REQUIRED -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("transfer-recipient-level-required")); }
            case PLAYER_NOT_FOUND -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("player-not-found")); }
            case RECIPIENT_CAP_REACHED -> { Sounds.error(player); player.sendMessage(recipientFullMessage(target)); }
            case TRANSFERS_DISABLED -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("transfers-disabled")); }
            case SELF_TRANSFER -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("transfer-self")); }
        }
        return true;
    }

    private String recipientFullMessage(OfflinePlayer target) {
        BankAccount account = plugin.getBankManager().getAccount(target.getUniqueId());
        LevelConfig level = account != null ? plugin.getConfigManager().getLevelConfig(account.getLevel()) : null;
        long balance = account != null ? account.getBalance() : 0;
        long cap = level != null ? level.getBankCap() : 0;
        return plugin.getConfigManager().msg("transfer-recipient-full")
                .replace("{balance}", plugin.getConfigManager().formatAmount(balance))
                .replace("{cap}", plugin.getConfigManager().formatCompactNumber(cap));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            String senderName = sender.getName();
            return allPlayerNames().stream()
                    .filter(name -> !name.equals(senderName))
                    .filter(name -> name.toLowerCase().startsWith(partial))
                    .collect(Collectors.toList());
        }
        return List.of();
    }

    @SuppressWarnings("deprecation")
    private List<String> allPlayerNames() {
        List<String> names = new ArrayList<>();
        for (org.bukkit.OfflinePlayer op : plugin.getServer().getOfflinePlayers()) {
            if ((op.hasPlayedBefore() || op.isOnline()) && op.getName() != null) {
                names.add(op.getName());
            }
        }
        return names;
    }
}
