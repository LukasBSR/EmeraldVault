package dev.lukasbsr.emeraldvault.util;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class WorldAccess {

    private WorldAccess() {}

    public static boolean check(EmeraldVault plugin, CommandSender sender) {
        if (!(sender instanceof Player player)) return true;
        return check(plugin, player);
    }

    public static boolean check(EmeraldVault plugin, Player player) {
        if (plugin.getConfigManager().isWorldAllowed(player)) return true;
        player.sendMessage(plugin.getConfigManager().msg("world-disabled"));
        Sounds.error(player);
        return false;
    }
}
