package dev.lukasbsr.emeraldvault.hook;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.RegisteredServiceProvider;

public class VaultHook {

    private final EmeraldVault plugin;
    private Economy economy;
    private EmeraldVaultEconomy provider;

    public VaultHook(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    public boolean setup() {
        if (plugin.getServer().getPluginManager().getPlugin("Vault") == null) return false;

        provider = new EmeraldVaultEconomy(plugin);
        plugin.getServer().getServicesManager().register(Economy.class, provider, plugin, ServicePriority.High);
        plugin.getLogger().info("Vault economy provider registered.");

        RegisteredServiceProvider<Economy> rsp = plugin.getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;

        economy = rsp.getProvider();
        plugin.getLogger().info("Vault economy hooked: " + economy.getName());
        return true;
    }

    public void shutdown() {
        if (provider != null) {
            plugin.getServer().getServicesManager().unregister(Economy.class, provider);
            provider = null;
        }
    }

    public boolean isAvailable() {
        return economy != null;
    }

    public Economy getEconomy() {
        return economy;
    }
}
