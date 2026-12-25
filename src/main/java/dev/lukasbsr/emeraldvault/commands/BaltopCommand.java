package dev.lukasbsr.emeraldvault.commands;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.util.WorldAccess;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.util.List;

public class BaltopCommand implements CommandExecutor {

    private final EmeraldVault plugin;

    public BaltopCommand(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!WorldAccess.check(plugin, sender)) return true;
        List<BankAccount> top = plugin.getDatabase().getTopBalances(10);

        sender.sendMessage("§6§l--- Top Bank Balances ---");
        for (int i = 0; i < top.size(); i++) {
            BankAccount acc = top.get(i);
            String name = plugin.getServer().getOfflinePlayer(acc.getPlayerUuid()).getName();
            if (name == null) name = "Unknown";
            sender.sendMessage("§e#" + (i + 1) + " §f" + name + " §7- §a" + plugin.getConfigManager().formatAmount(acc.getBalance()));
        }
        return true;
    }
}
