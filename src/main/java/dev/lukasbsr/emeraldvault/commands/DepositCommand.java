package dev.lukasbsr.emeraldvault.commands;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.bank.BankManager;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.util.AmountParser;
import dev.lukasbsr.emeraldvault.util.ItemCounter;
import dev.lukasbsr.emeraldvault.util.Sounds;
import dev.lukasbsr.emeraldvault.util.WorldAccess;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class DepositCommand implements CommandExecutor {

    private final EmeraldVault plugin;

    public DepositCommand(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Player only.");
            return true;
        }
        if (!WorldAccess.check(plugin, player)) return true;

        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        long inHand = ItemCounter.countInInventory(player, currency,
                plugin, plugin.getConfigManager().isBankVerifiedCurrencyEnabled());

        long amount;
        if (args.length == 0) {
            amount = inHand;
        } else {
            amount = AmountParser.parse(args[0], inHand);
            if (amount <= 0) {
                player.sendMessage(plugin.getConfigManager().msg("invalid-amount"));
                return true;
            }
        }

        BankAccount account = plugin.getBankManager().getAccount(player);
        long before = account.getBalance();
        BankManager.DepositResult result = plugin.getBankManager().deposit(player, amount);
        long moved = Math.max(0, plugin.getBankManager().getAccount(player).getBalance() - before);

        switch (result) {
            case SUCCESS, PARTIAL -> {
                Sounds.deposit(player);
                String msg = plugin.getConfigManager().msg("deposit-success")
                        .replace("{amount}", plugin.getConfigManager().formatAmount(moved));
                player.sendMessage(msg);
                if (result == BankManager.DepositResult.PARTIAL) {
                    player.sendMessage(plugin.getConfigManager().msg("deposit-cap-reached"));
                }
            }
            case CAP_REACHED -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("deposit-cap-reached")); }
            case NO_ITEMS -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("deposit-no-items")
                    .replace("{currency}", currency.name().toLowerCase())); }
        }
        return true;
    }
}
