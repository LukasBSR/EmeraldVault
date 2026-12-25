package dev.lukasbsr.emeraldvault.listener;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;

public class PlayerListener implements Listener {

    private final EmeraldVault plugin;

    public PlayerListener(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (plugin.getConfigManager().isWorldAllowed(player)) {
            plugin.getInterestManager().markOnline(player);
        }
        List<String> notifications = plugin.getBankManager().drainPendingNotifications(player.getUniqueId());
        for (String msg : notifications) {
            player.sendMessage(msg);
        }
        if (player.hasPermission("emeraldvault.admin") && plugin.getConfigManager().hasValidationWarnings()) {
            plugin.getServer().getScheduler().runTaskLater(plugin,
                    () -> player.sendMessage(plugin.getConfigManager().prefix() + "§cConfig error."), 20L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        // markOffline settles + persists; flushAccount then evicts so the cache never holds a
        // stale offline copy. MONITOR priority ensures other quit handlers (e.g. bank-funded
        // trade refunds) have already written their changes before we evict.
        plugin.getInterestManager().markOffline(event.getPlayer());
        plugin.getBankManager().flushAccount(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        boolean fromAllowed = plugin.getConfigManager().isWorldAllowed(event.getFrom().getName());
        boolean toAllowed = plugin.getConfigManager().isWorldAllowed(player);
        if (!fromAllowed && toAllowed) {
            plugin.getInterestManager().markOnline(player);
        } else if (fromAllowed && !toAllowed) {
            plugin.getInterestManager().markOffline(player);
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof dev.lukasbsr.emeraldvault.gui.BankGuiHolder) {
                player.closeInventory();
            }
        }
    }
}
