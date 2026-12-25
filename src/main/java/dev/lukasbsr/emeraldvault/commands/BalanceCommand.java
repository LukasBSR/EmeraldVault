package dev.lukasbsr.emeraldvault.commands;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.util.ItemCounter;
import dev.lukasbsr.emeraldvault.util.WorldAccess;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class BalanceCommand implements CommandExecutor {

    private final EmeraldVault plugin;

    public BalanceCommand(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!WorldAccess.check(plugin, sender)) return true;
        if (args.length > 0) {
            OfflinePlayer target = plugin.getServer().getOfflinePlayer(args[0]);
            if (!target.hasPlayedBefore() && !target.isOnline()) {
                sender.sendMessage(plugin.getConfigManager().msg("player-not-found"));
                return true;
            }
            BankAccount targetAccount = plugin.getBankManager().getAccount(target.getUniqueId());
            if (targetAccount == null) {
                sender.sendMessage(plugin.getConfigManager().msg("player-not-found"));
                return true;
            }
            String name = target.getName() != null ? target.getName() : args[0];
            sender.sendMessage(plugin.getConfigManager().msg("balance-other")
                    .replace("{player}", name)
                    .replace("{bank}", plugin.getConfigManager().formatAmount(targetAccount.getBalance())));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Player only.");
            return true;
        }

        BankAccount account = plugin.getBankManager().getAccount(player);
        long hand = ItemCounter.countInInventory(player, plugin.getConfigManager().getCurrencyMaterial(),
                plugin, plugin.getConfigManager().isBankVerifiedCurrencyEnabled());
        long bank = account.getBalance();

        String msg = plugin.getConfigManager().msg(hand > 0 ? "balance-with-hand" : "balance")
                .replace("{bank}", plugin.getConfigManager().formatAmount(bank))
                .replace("{hand}", plugin.getConfigManager().formatAmount(hand))
                .replace("{total}", plugin.getConfigManager().formatAmount(bank + hand));
        player.sendMessage(msg);
        return true;
    }
}
