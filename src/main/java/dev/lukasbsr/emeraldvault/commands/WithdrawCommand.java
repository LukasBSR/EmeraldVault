package dev.lukasbsr.emeraldvault.commands;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.bank.BankManager;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.util.AmountParser;
import dev.lukasbsr.emeraldvault.util.Sounds;
import dev.lukasbsr.emeraldvault.util.WorldAccess;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class WithdrawCommand implements CommandExecutor {

    private final EmeraldVault plugin;

    public WithdrawCommand(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Player only.");
            return true;
        }
        if (!WorldAccess.check(plugin, player)) return true;

        BankAccount account = plugin.getBankManager().getAccount(player);
        long balance = account.getBalance();

        long amount;
        if (args.length == 0) {
            amount = Math.min(plugin.getConfigManager().getDefaultWithdrawAmount(), balance);
        } else {
            amount = AmountParser.parse(args[0], balance);
            if (amount <= 0) {
                player.sendMessage(plugin.getConfigManager().msg("invalid-amount"));
                return true;
            }
        }

        long before = account.getBalance();
        BankManager.WithdrawResult result = plugin.getBankManager().withdraw(player, amount);
        long moved = Math.max(0, before - plugin.getBankManager().getAccount(player).getBalance());

        switch (result) {
            case SUCCESS -> {
                Sounds.withdraw(player);
                player.sendMessage(plugin.getConfigManager().msg("withdraw-success")
                        .replace("{amount}", plugin.getConfigManager().formatAmount(moved)));
            }
            case NO_BALANCE -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("withdraw-no-balance")); }
            case NO_SPACE -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("withdraw-no-space")); }
        }
        return true;
    }
}
