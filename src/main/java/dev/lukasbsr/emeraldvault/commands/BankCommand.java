package dev.lukasbsr.emeraldvault.commands;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.bank.BankManager;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.LevelConfig;
import dev.lukasbsr.emeraldvault.util.Sounds;
import dev.lukasbsr.emeraldvault.util.WorldAccess;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class BankCommand implements CommandExecutor, TabCompleter {

    private final EmeraldVault plugin;

    public BankCommand(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!WorldAccess.check(plugin, sender)) return true;
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Player only for GUI.");
                return true;
            }
            plugin.getGUIManager().openMain(player);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "help" -> {
                sender.sendMessage("§8§m                                        ");
                sender.sendMessage("§e/bank §7» §fOpen the bank GUI");
                sender.sendMessage("§e/bank upgrade §7» §fUpgrade your bank level");
                sender.sendMessage("§e/bank help §7» §fShow this help");
                sender.sendMessage("§e/balance §7» §fView bank and hand balance");
                sender.sendMessage("§e/deposit §7[all|half|amount] §7» §fDeposit emeralds");
                sender.sendMessage("§e/withdraw §7[all|half|amount] §7» §fWithdraw emeralds");
                sender.sendMessage("§e/pay §7<player> <amount> §7» §fPay another player");
                sender.sendMessage("§e/interest §7» §fTime until next interest payout");
                sender.sendMessage("§e/baltop §7» §fTop 10 bank balances");
                sender.sendMessage("§8§m                                        ");
            }
            case "upgrade" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage("Player only."); return true; }
                BankManager.UpgradeResult result = plugin.getBankManager().upgrade(player);
                BankAccount acc = plugin.getBankManager().getAccount(player);
                switch (result) {
                    case SUCCESS -> player.sendMessage(plugin.getConfigManager().msg("upgrade-success")
                            .replace("{level}", String.valueOf(acc.getLevel())));
                    case MAX_LEVEL -> player.sendMessage(plugin.getConfigManager().msg("upgrade-max-level"));
                    case INSUFFICIENT_FUNDS -> {
                        int nextLevel = acc.getLevel() + 1;
                        LevelConfig next = plugin.getConfigManager().getLevelConfig(nextLevel);
                        player.sendMessage(plugin.getConfigManager().msg("upgrade-insufficient-funds")
                                .replace("{cost}", next != null ? plugin.getConfigManager().formatAmount(next.getUpgradeCostEmeralds()) : "?")
                                .replace("{item}", next != null ? formatItemCosts(next) : ""));
                    }
                    case PLACEHOLDER_REQUIRED -> player.sendMessage(plugin.getConfigManager().msg("upgrade-placeholder-required"));
                }
            }
            case "autodeposit" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage("Player only."); return true; }
                BankAccount acc = plugin.getBankManager().getAccount(player);
                if (!plugin.getConfigManager().isAutoDepositFeatureEnabled()) {
                    player.sendMessage(plugin.getConfigManager().msg("no-permission")); return true;
                }
                if (!plugin.getConfigManager().isPlayerAutoDepositToggleAllowed()) {
                    player.sendMessage(plugin.getConfigManager().msg("no-permission")); return true;
                }
                if (!plugin.getConfigManager().hasUnlock(acc.getLevel(), "AUTO_DEPOSIT_TOGGLE")) {
                    player.sendMessage(plugin.getConfigManager().msg("auto-deposit-not-unlocked")); return true;
                }
                plugin.getBankManager().toggleAutoDeposit(player);
                boolean enabled = plugin.getBankManager().getAccount(player).isAutoDepositEnabled();
                if (enabled) Sounds.settingEnabled(player); else Sounds.settingDisabled(player);
                player.sendMessage(plugin.getConfigManager().msg(enabled ? "auto-deposit-activated" : "auto-deposit-deactivated"));
            }
            case "bankfund" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage("Player only."); return true; }
                BankAccount acc = plugin.getBankManager().getAccount(player);
                if (!plugin.getConfigManager().isBankFundedTradesPlayerToggleAllowed()) {
                    player.sendMessage(plugin.getConfigManager().msg("no-permission")); return true;
                }
                if (!plugin.getConfigManager().hasUnlock(acc.getLevel(), "BANK_FUNDED_TRADES")) {
                    player.sendMessage(plugin.getConfigManager().msg("bank-funded-not-unlocked")); return true;
                }
                plugin.getBankManager().toggleBankFunded(player);
                boolean enabled = plugin.getBankManager().getAccount(player).isBankFundedEnabled();
                if (enabled) Sounds.settingEnabled(player); else Sounds.settingDisabled(player);
                player.sendMessage(plugin.getConfigManager().msg(enabled ? "bank-funded-activated" : "bank-funded-deactivated"));
            }
            default -> sender.sendMessage("§7Unknown subcommand.");
        }
        return true;
    }

    private String formatItemCosts(LevelConfig level) {
        if (level.getUpgradeCostItems().isEmpty()) return "";
        StringBuilder builder = new StringBuilder();
        for (java.util.Map.Entry<org.bukkit.Material, Integer> entry : level.getUpgradeCostItems().entrySet()) {
            builder.append(" §7+ §6")
                    .append(entry.getValue())
                    .append("x ")
                    .append(formatMaterial(entry.getKey()));
        }
        return builder.toString();
    }

    private String formatMaterial(org.bukkit.Material material) {
        return material.name().replace("_", " ").toLowerCase();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return filter(List.of("help", "upgrade", "autodeposit", "bankfund"), args[0]);
        }

        return List.of();
    }

    private List<String> filter(List<String> options, String partial) {
        return options.stream()
                .filter(s -> s.toLowerCase().startsWith(partial.toLowerCase()))
                .collect(Collectors.toList());
    }
}
