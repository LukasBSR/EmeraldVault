package dev.lukasbsr.emeraldvault.commands;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.util.WorldAccess;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class InterestCommand implements CommandExecutor {

    private final EmeraldVault plugin;

    public InterestCommand(EmeraldVault plugin) {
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
        plugin.getBankManager().processDueSavingsTransfers(account);
        plugin.getInterestManager().settleAccount(account);
        long seconds = plugin.getInterestManager().getSecondsUntilNextPayout();

        String time = formatTime(seconds);
        player.sendMessage(plugin.getConfigManager().msg("interest-timer").replace("{time}", time));
        return true;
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
