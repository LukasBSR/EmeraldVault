package dev.lukasbsr.emeraldvault.listener;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.gui.BankGuiHolder;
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
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryHolder;

public class GUIListener implements Listener {

    private final EmeraldVault plugin;

    public GUIListener(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    // ── Main click handler ────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (!(holder instanceof BankGuiHolder bankGui)) return;
        event.setCancelled(true);
        if (!plugin.getConfigManager().isWorldAllowed(player)) {
            Sounds.error(player);
            player.closeInventory();
            return;
        }
        if (event.getCurrentItem() == null) return;

        int slot = event.getRawSlot();
        if (slot >= event.getView().getTopInventory().getSize()) return;

        switch (bankGui.getScreen()) {
            case MAIN             -> handleMain(player, slot);
            case ACCOUNT          -> handleAccount(player, slot);
            case DEPOSIT          -> handleAmount(player, slot, "DEPOSIT");
            case WITHDRAW         -> handleAmount(player, slot, "WITHDRAW");
            case LEVELS           -> handleLevels(player, slot);
            case HISTORY          -> handleHistory(player, slot, bankGui.getPage(), bankGui.getHistoryFilter());
            case SETTINGS         -> handleSettings(player, slot);
            case TRANSFER         -> handleTransfer(player, slot, bankGui.getPage());
            case AMOUNT_INPUT     -> plugin.getGUIManager().handleAmountInputClick(player, slot);
            case SAVINGS          -> handleSavings(player, slot);
            case SAVINGS_DEPOSIT  -> handleSavingsAmount(player, slot, "SAVINGS_DEPOSIT");
            case SAVINGS_WITHDRAW -> handleSavingsAmount(player, slot, "SAVINGS_WITHDRAW");
        }
    }

    // ── GUI handlers ──────────────────────────────────────────────────────────

    private void handleMain(Player player, int slot) {
        boolean settingsEnabled = plugin.getConfigManager().isBankSettingsGuiEnabled();
        switch (slot) {
            case 10 -> plugin.getGUIManager().openAccount(player);
            case 14 -> {
                BankAccount acc = plugin.getBankManager().getAccount(player);
                if (plugin.getConfigManager().hasUnlock(acc.getLevel(), "TRANSACTION_HISTORY")) {
                    plugin.getGUIManager().openHistory(player);
                }
            }
            case 12 -> plugin.getGUIManager().openLevels(player);
            case 16 -> {
                BankAccount acc = plugin.getBankManager().getAccount(player);
                if (plugin.getConfigManager().isInterestAccountEnabled()
                        && plugin.getConfigManager().hasUnlock(acc.getLevel(), "INTEREST_ACCOUNT")) {
                    plugin.getGUIManager().openSavings(player);
                } else {
                    Sounds.error(player);
                }
            }
            case 35 -> {
                if (settingsEnabled) plugin.getGUIManager().openSettings(player);
            }
            case 31 -> player.closeInventory();
        }
    }

    private void handleAccount(Player player, int slot) {
        switch (slot) {
            case 11 -> plugin.getGUIManager().openDepositAmount(player);
            case 13 -> plugin.getGUIManager().openWithdrawAmount(player);
            case 15 -> {
                BankAccount acc = plugin.getBankManager().getAccount(player);
                if (plugin.getConfigManager().isTransfersEnabled()
                        && plugin.getConfigManager().hasUnlock(acc.getLevel(), "TRANSFERS")) {
                    plugin.getGUIManager().openTransfer(player);
                } else {
                    Sounds.error(player);
                }
            }
            case 31 -> plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                    plugin.getGUIManager().openMain(player), 1L);
        }
    }

    private void handleAmount(Player player, int slot, String action) {
        switch (slot) {
            case 11 -> processAmount(player, action, "all");
            case 13 -> processAmount(player, action, "half");
            case 15 -> plugin.getGUIManager().openAmountInput(player, action);
            case 18 -> plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                    plugin.getGUIManager().openAccount(player), 1L);
        }
    }

    private void handleLevels(Player player, int slot) {
        if (slot == player.getOpenInventory().getTopInventory().getSize() - 5) {
            plugin.getGUIManager().openMain(player);
            return;
        }

        BankAccount acc = plugin.getBankManager().getAccount(player);
        int level = plugin.getGUIManager().levelAtSlot(slot);
        if (level != acc.getLevel() + 1) return;

        BankManager.UpgradeResult result = plugin.getBankManager().upgrade(player);
        switch (result) {
            case SUCCESS -> {
                Sounds.upgrade(player);
                player.sendMessage(plugin.getConfigManager().msg("upgrade-success")
                        .replace("{level}", String.valueOf(plugin.getBankManager().getAccount(player).getLevel())));
                plugin.getGUIManager().openLevels(player);
            }
            case MAX_LEVEL -> {
                Sounds.error(player);
                player.sendMessage(plugin.getConfigManager().msg("upgrade-max-level"));
            }
            case INSUFFICIENT_FUNDS -> {
                Sounds.error(player);
                LevelConfig next = plugin.getConfigManager().getLevelConfig(level);
                player.sendMessage(plugin.getConfigManager().msg("upgrade-insufficient-funds")
                        .replace("{cost}", next != null ? plugin.getConfigManager().formatAmount(next.getUpgradeCostEmeralds()) : "?")
                        .replace("{item}", next != null ? formatItemCosts(next) : ""));
            }
            case PLACEHOLDER_REQUIRED -> {
                Sounds.error(player);
                player.sendMessage(plugin.getConfigManager().msg("upgrade-placeholder-required"));
            }
        }
    }

    private String formatItemCosts(LevelConfig level) {
        if (level.getUpgradeCostItems().isEmpty()) return "";
        StringBuilder builder = new StringBuilder();
        for (java.util.Map.Entry<org.bukkit.Material, Integer> entry : level.getUpgradeCostItems().entrySet()) {
            builder.append(" §7+ §6")
                    .append(entry.getValue())
                    .append("x ")
                    .append(entry.getKey().name().replace("_", " ").toLowerCase());
        }
        return builder.toString();
    }

    private void handleHistory(Player player, int slot, int page, BankGuiHolder.HistoryFilter filter) {
        int maxPages = plugin.getConfigManager().getTransactionHistoryPages();
        int bottom = player.getOpenInventory().getTopInventory().getSize() - 9;
        if (slot == bottom && maxPages > 1 && page > 0 && isArrowButton(player, slot)) {
            plugin.getGUIManager().openHistory(player, page - 1, filter);
        } else if (slot == bottom + 4) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                    plugin.getGUIManager().openMain(player), 1L);
        } else if (slot == bottom + 5) {
            plugin.getGUIManager().openHistory(player, 0, filter.next());
        } else if (slot == bottom + 8 && maxPages > 1 && page < maxPages - 1 && isArrowButton(player, slot)) {
            plugin.getGUIManager().openHistory(player, page + 1, filter);
        }
    }

    private void handleTransfer(Player player, int slot, int page) {
        int bottom = player.getOpenInventory().getTopInventory().getSize() - 9;
        if (slot == bottom && page > 0 && isArrowButton(player, slot)) {
            plugin.getGUIManager().openTransfer(player, page - 1);
            return;
        }
        if (slot == bottom + 4) {
            plugin.getGUIManager().openAccount(player);
            return;
        }
        if (slot == bottom + 8 && isArrowButton(player, slot)) {
            plugin.getGUIManager().openTransfer(player, page + 1);
            return;
        }
        java.util.UUID target = plugin.getGUIManager().transferTargetAtSlot(player, slot, page);
        if (target == null) return;
        if (!plugin.getGUIManager().canReceiveTransfers(target)) {
            Sounds.error(player);
            return;
        }
        plugin.getGUIManager().openAmountInput(player, "TRANSFER:" + target);
    }

    private boolean isArrowButton(Player player, int slot) {
        return player.getOpenInventory().getTopInventory().getItem(slot) != null
                && player.getOpenInventory().getTopInventory().getItem(slot).getType() == org.bukkit.Material.PLAYER_HEAD;
    }

    private void handleSettings(Player player, int slot) {
        BankAccount acc = plugin.getBankManager().getAccount(player);
        switch (slot) {
            case 11 -> {
                if (!plugin.getConfigManager().isPlayerAutoDepositToggleAllowed()) return;
                if (!plugin.getConfigManager().hasUnlock(acc.getLevel(), "AUTO_DEPOSIT_TOGGLE")) {
                    Sounds.error(player);
                    player.sendMessage(plugin.getConfigManager().msg("auto-deposit-not-unlocked"));
                    return;
                }
                plugin.getBankManager().toggleAutoDeposit(player);
                boolean enabled = plugin.getBankManager().getAccount(player).isAutoDepositEnabled();
                if (enabled) Sounds.settingEnabled(player); else Sounds.settingDisabled(player);
                player.sendMessage(plugin.getConfigManager().msg(enabled ? "auto-deposit-activated" : "auto-deposit-deactivated"));
                plugin.getGUIManager().openSettings(player);
            }
            case 15 -> {
                if (!plugin.getConfigManager().isBankFundedTradesPlayerToggleAllowed()) return;
                if (!plugin.getConfigManager().hasUnlock(acc.getLevel(), "BANK_FUNDED_TRADES")) {
                    Sounds.error(player);
                    player.sendMessage(plugin.getConfigManager().msg("bank-funded-not-unlocked"));
                    return;
                }
                plugin.getBankManager().toggleBankFunded(player);
                boolean enabled = plugin.getBankManager().getAccount(player).isBankFundedEnabled();
                if (enabled) Sounds.settingEnabled(player); else Sounds.settingDisabled(player);
                player.sendMessage(plugin.getConfigManager().msg(enabled ? "bank-funded-activated" : "bank-funded-deactivated"));
                plugin.getGUIManager().openSettings(player);
            }
            case 22 -> plugin.getGUIManager().openMain(player);
        }
    }

    // ── Process all/half (custom amount handled by ChatInputListener) ─────────

    private void processAmount(Player player, String action, String keyword) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        long max = action.equals("DEPOSIT")
                ? ItemCounter.countInInventory(player, plugin.getConfigManager().getCurrencyMaterial(),
                        plugin, plugin.getConfigManager().isBankVerifiedCurrencyEnabled())
                : account.getBalance();
        long amount = AmountParser.parse(keyword, max);

        if (amount <= 0) {
            Sounds.error(player);
            player.sendMessage(plugin.getConfigManager().msg("invalid-amount"));
            plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                    plugin.getGUIManager().openMain(player), 1L);
            return;
        }

        if (action.equals("DEPOSIT")) {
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
        } else {
            long before = account.getBalance();
            BankManager.WithdrawResult wr = plugin.getBankManager().withdraw(player, amount);
            long moved = Math.max(0, before - plugin.getBankManager().getAccount(player).getBalance());
            String fmtAmount = plugin.getConfigManager().formatAmount(moved);
            switch (wr) {
                case SUCCESS    -> { Sounds.withdraw(player); player.sendMessage(plugin.getConfigManager().msg("withdraw-success").replace("{amount}", fmtAmount)); }
                case NO_BALANCE -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("withdraw-no-balance")); }
                case NO_SPACE   -> { Sounds.error(player); player.sendMessage(plugin.getConfigManager().msg("withdraw-no-space")); }
            }
        }

        plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                plugin.getGUIManager().openAccount(player), 1L);
    }

    // ── Savings handlers ──────────────────────────────────────────────────────

    private void handleSavings(Player player, int slot) {
        switch (slot) {
            case 31 -> {
                plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                        plugin.getGUIManager().openMain(player), 1L);
                return;
            }
        }
        if (isSavingsDepositSlot(player, slot)) {
            if (maxSavingsAmount(player, true) > 0) {
                plugin.getGUIManager().openSavingsDepositAmount(player);
            } else {
                Sounds.error(player);
            }
            return;
        }
        if (isSavingsWithdrawSlot(player, slot)) {
            if (maxSavingsAmount(player, false) > 0) {
                plugin.getGUIManager().openSavingsWithdrawAmount(player);
            } else {
                Sounds.error(player);
            }
        }
    }

    private boolean isSavingsDepositSlot(Player player, int slot) {
        return plugin.getGUIManager().isSavingsInterestActive(player) ? slot == 10 : slot == 11;
    }

    private boolean isSavingsWithdrawSlot(Player player, int slot) {
        return plugin.getGUIManager().isSavingsInterestActive(player) ? slot == 12 : slot == 13;
    }

    private long maxSavingsAmount(Player player, boolean deposit) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
        if (deposit) {
            long cap = lvl != null ? lvl.getInterestAccountCap() : 0;
            long pendingDeposits = plugin.getBankManager().getPendingSavingsAmount(
                    account.getPlayerUuid(), PendingSavingsTransfer.Type.DEPOSIT);
            return Math.min(account.getBalance(), Math.max(0, cap - account.getInterestBalance() - pendingDeposits));
        }
        long bankCap = lvl != null ? lvl.getBankCap() : 0;
        long pendingWithdrawals = plugin.getBankManager().getPendingSavingsAmount(
                account.getPlayerUuid(), PendingSavingsTransfer.Type.WITHDRAW);
        long bankSpace = Math.max(0, bankCap - account.getBalance() - pendingWithdrawals);
        return Math.min(account.getInterestBalance(), bankSpace);
    }

    private void handleSavingsAmount(Player player, int slot, String action) {
        switch (slot) {
            case 11 -> processSavingsAmount(player, action, "all");
            case 13 -> processSavingsAmount(player, action, "half");
            case 15 -> plugin.getGUIManager().openAmountInput(player, action);
            case 18 -> plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                    plugin.getGUIManager().openSavings(player), 1L);
        }
    }

    private void processSavingsAmount(Player player, String action, String keyword) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        long max;
        if (action.equals("SAVINGS_DEPOSIT")) {
            LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
            long cap = lvl != null ? lvl.getInterestAccountCap() : 0;
            long pendingDeposits = plugin.getBankManager().getPendingSavingsAmount(
                    account.getPlayerUuid(), PendingSavingsTransfer.Type.DEPOSIT);
            max = Math.min(account.getBalance(), Math.max(0, cap - account.getInterestBalance() - pendingDeposits));
        } else {
            LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
            long bankCap = lvl != null ? lvl.getBankCap() : 0;
            long pendingWithdrawals = plugin.getBankManager().getPendingSavingsAmount(
                    account.getPlayerUuid(), PendingSavingsTransfer.Type.WITHDRAW);
            long bankSpace = Math.max(0, bankCap - account.getBalance() - pendingWithdrawals);
            max = Math.min(account.getInterestBalance(), bankSpace);
        }

        long amount = AmountParser.parse(keyword, max);
        if (amount <= 0) {
            Sounds.error(player);
            player.sendMessage(plugin.getConfigManager().msg("invalid-amount"));
            plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                    plugin.getGUIManager().openSavings(player), 1L);
            return;
        }

        String fmtAmount = plugin.getConfigManager().formatAmount(amount);
        if (action.equals("SAVINGS_DEPOSIT")) {
            BankManager.SavingsTransferResult result = plugin.getBankManager().depositToInterestAccount(player, amount);
            if (result == BankManager.SavingsTransferResult.SUCCESS) Sounds.success(player); else Sounds.error(player);
            player.sendMessage(result == BankManager.SavingsTransferResult.SUCCESS
                    ? plugin.getConfigManager().msg("savings-deposit-success").replace("{amount}", fmtAmount)
                    : plugin.getBankManager().savingsFailureMessage(result, true));
        } else {
            BankManager.SavingsTransferResult result = plugin.getBankManager().withdrawFromInterestAccount(player, amount);
            if (result == BankManager.SavingsTransferResult.SUCCESS) Sounds.success(player); else Sounds.error(player);
            player.sendMessage(result == BankManager.SavingsTransferResult.SUCCESS
                    ? plugin.getConfigManager().msg("savings-withdraw-success").replace("{amount}", fmtAmount)
                    : plugin.getBankManager().savingsFailureMessage(result, false));
        }

        plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                plugin.getGUIManager().openSavings(player), 1L);
    }
}
