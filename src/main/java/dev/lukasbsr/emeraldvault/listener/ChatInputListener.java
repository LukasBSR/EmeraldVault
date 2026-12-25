package dev.lukasbsr.emeraldvault.listener;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.bank.BankManager;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.LevelConfig;
import dev.lukasbsr.emeraldvault.model.PendingSavingsTransfer;
import dev.lukasbsr.emeraldvault.util.AmountParser;
import dev.lukasbsr.emeraldvault.util.ItemCounter;
import dev.lukasbsr.emeraldvault.util.Sounds;
import dev.lukasbsr.emeraldvault.util.WorldAccess;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public class ChatInputListener implements Listener {

    private final EmeraldVault plugin;

    public ChatInputListener(EmeraldVault plugin) {
        this.plugin = plugin;
        plugin.getGUIManager().setAmountInputHandler(this::processInput);
    }

    // Legacy Bukkit chat event (deprecated on Paper, but present on both Paper and Spigot/CraftBukkit)
    // so the chat-input fallback works regardless of server software.
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String action = plugin.getGUIManager().getPendingChat(player.getUniqueId());
        if (action == null) return;

        event.setCancelled(true);
        String message = event.getMessage().trim();

        plugin.getServer().getScheduler().runTask(plugin, () -> {
            plugin.getGUIManager().clearPendingChat(player.getUniqueId());
            if (!WorldAccess.check(plugin, player)) return;
            processInput(player, action, message);
        });
    }

    private void processInput(Player player, String action, String message) {
        boolean isSavings = action.equals("SAVINGS_DEPOSIT") || action.equals("SAVINGS_WITHDRAW");
        boolean isTransfer = action.startsWith("TRANSFER:");

        if (message.equalsIgnoreCase("cancel")) {
            if (isSavings) plugin.getGUIManager().openSavings(player);
            else if (isTransfer) plugin.getGUIManager().openTransfer(player);
            else plugin.getGUIManager().openMain(player);
            return;
        }

        BankAccount account = plugin.getBankManager().getAccount(player);
        long max;
        if (isTransfer) {
            max = account.getBalance();
        } else {
            max = switch (action) {
                case "DEPOSIT" -> ItemCounter.countInInventory(player, plugin.getConfigManager().getCurrencyMaterial(),
                        plugin, plugin.getConfigManager().isBankVerifiedCurrencyEnabled());
                case "WITHDRAW" -> account.getBalance();
                case "SAVINGS_DEPOSIT" -> {
                    LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
                    long cap = lvl != null ? lvl.getInterestAccountCap() : 0;
                    long pendingDeposits = plugin.getBankManager().getPendingSavingsAmount(
                            account.getPlayerUuid(), PendingSavingsTransfer.Type.DEPOSIT);
                    yield Math.min(account.getBalance(), Math.max(0, cap - account.getInterestBalance() - pendingDeposits));
                }
                default -> {
                    LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
                    long bankCap = lvl != null ? lvl.getBankCap() : 0;
                    long pendingWithdrawals = plugin.getBankManager().getPendingSavingsAmount(
                            account.getPlayerUuid(), PendingSavingsTransfer.Type.WITHDRAW);
                    long bankSpace = Math.max(0, bankCap - account.getBalance() - pendingWithdrawals);
                    yield Math.min(account.getInterestBalance(), bankSpace);
                }
            };
        }

        long amount = AmountParser.parse(message, max);
        if (amount <= 0) {
            Sounds.error(player);
            player.sendMessage(plugin.getConfigManager().msg("invalid-amount"));
            if (isSavings) plugin.getGUIManager().openSavings(player);
            else if (isTransfer) plugin.getGUIManager().openTransfer(player);
            else plugin.getGUIManager().openMain(player);
            return;
        }

        if (isTransfer) {
            String fmtAmount = plugin.getConfigManager().formatAmount(amount);
            UUID targetUuid = UUID.fromString(action.substring("TRANSFER:".length()));
            org.bukkit.OfflinePlayer target = plugin.getServer().getOfflinePlayer(targetUuid);
            BankManager.TransferResult result = plugin.getBankManager().transfer(player, targetUuid, amount);
            switch (result) {
                case SUCCESS -> {
                    Sounds.transfer(player);
                    String targetName = target.getName() != null ? target.getName() : targetUuid.toString().substring(0, 8);
                    player.sendMessage(plugin.getConfigManager().msg("transfer-success")
                            .replace("{amount}", fmtAmount)
                            .replace("{player}", targetName));
                    Player onlineTarget = target.getPlayer();
                    if (onlineTarget != null) {
                        onlineTarget.sendMessage(plugin.getConfigManager().msg("transfer-received")
                                .replace("{amount}", fmtAmount)
                                .replace("{player}", player.getName()));
                    }
                }
                case INSUFFICIENT_FUNDS -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("withdraw-no-balance")); }
                case LEVEL_REQUIRED -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("transfer-level-required")); }
                case PLAYER_NOT_FOUND -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("player-not-found")); }
                case RECIPIENT_CAP_REACHED -> { Sounds.error(player); player.sendMessage(recipientFullMessage(target)); }
                case RECIPIENT_LEVEL_REQUIRED -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("transfer-recipient-level-required")); }
                case TRANSFERS_DISABLED -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("transfers-disabled")); }
                case SELF_TRANSFER -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("transfer-self")); }
            }
            plugin.getGUIManager().openMain(player);
            return;
        }

        switch (action) {
            case "DEPOSIT" -> {
                long before = account.getBalance();
                BankManager.DepositResult dr = plugin.getBankManager().deposit(player, amount);
                long moved = Math.max(0, plugin.getBankManager().getAccount(player).getBalance() - before);
                String fmtAmount = plugin.getConfigManager().formatAmount(moved);
                switch (dr) {
                    case SUCCESS     -> { Sounds.deposit(player); player.sendMessage(plugin.getConfigManager().msg("deposit-success").replace("{amount}", fmtAmount)); }
                    case PARTIAL     -> { Sounds.deposit(player); player.sendMessage(plugin.getConfigManager().msg("deposit-success").replace("{amount}", fmtAmount)); player.sendMessage(plugin.getConfigManager().msg("deposit-cap-reached")); }
                    case CAP_REACHED -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("deposit-cap-reached")); }
                    case NO_ITEMS    -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("deposit-no-items").replace("{currency}", plugin.getConfigManager().getCurrencyMaterial().name().toLowerCase())); }
                }
                plugin.getGUIManager().openMain(player);
            }
            case "WITHDRAW" -> {
                long before = account.getBalance();
                BankManager.WithdrawResult wr = plugin.getBankManager().withdraw(player, amount);
                long moved = Math.max(0, before - plugin.getBankManager().getAccount(player).getBalance());
                String fmtAmount = plugin.getConfigManager().formatAmount(moved);
                switch (wr) {
                    case SUCCESS    -> { Sounds.withdraw(player); player.sendMessage(plugin.getConfigManager().msg("withdraw-success").replace("{amount}", fmtAmount)); }
                    case NO_BALANCE -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("withdraw-no-balance")); }
                    case NO_SPACE   -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("withdraw-no-space")); }
                }
                plugin.getGUIManager().openMain(player);
            }
            case "SAVINGS_DEPOSIT" -> {
                String fmtAmount = plugin.getConfigManager().formatAmount(amount);
                BankManager.SavingsTransferResult result = plugin.getBankManager().depositToInterestAccount(player, amount);
                if (result == BankManager.SavingsTransferResult.SUCCESS) Sounds.success(player); else Sounds.error(player);
                player.sendMessage(result == BankManager.SavingsTransferResult.SUCCESS
                        ? plugin.getConfigManager().msg("savings-deposit-success").replace("{amount}", fmtAmount)
                        : plugin.getBankManager().savingsFailureMessage(result, true));
                plugin.getGUIManager().openSavings(player);
            }
            case "SAVINGS_WITHDRAW" -> {
                String fmtAmount = plugin.getConfigManager().formatAmount(amount);
                BankManager.SavingsTransferResult result = plugin.getBankManager().withdrawFromInterestAccount(player, amount);
                if (result == BankManager.SavingsTransferResult.SUCCESS) Sounds.success(player); else Sounds.error(player);
                player.sendMessage(result == BankManager.SavingsTransferResult.SUCCESS
                        ? plugin.getConfigManager().msg("savings-withdraw-success").replace("{amount}", fmtAmount)
                        : plugin.getBankManager().savingsFailureMessage(result, false));
                plugin.getGUIManager().openSavings(player);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.getGUIManager().clearPendingChat(event.getPlayer().getUniqueId());
        plugin.getGUIManager().clearPendingSign(event.getPlayer().getUniqueId());
    }

    private String recipientFullMessage(org.bukkit.OfflinePlayer target) {
        BankAccount account = plugin.getBankManager().getAccount(target.getUniqueId());
        LevelConfig level = account != null ? plugin.getConfigManager().getLevelConfig(account.getLevel()) : null;
        long balance = account != null ? account.getBalance() : 0;
        long cap = level != null ? level.getBankCap() : 0;
        return plugin.getConfigManager().msg("transfer-recipient-full")
                .replace("{balance}", plugin.getConfigManager().formatAmount(balance))
                .replace("{cap}", plugin.getConfigManager().formatCompactNumber(cap));
    }
}
