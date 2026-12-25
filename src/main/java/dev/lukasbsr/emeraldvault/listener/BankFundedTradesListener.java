package dev.lukasbsr.emeraldvault.listener;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.Transaction;
import dev.lukasbsr.emeraldvault.util.ItemCounter;
import dev.lukasbsr.emeraldvault.util.Sounds;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.TradeSelectEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pre-funds merchant input slots from the bank so vanilla can execute trades normally.
 *
 * Session lifecycle:
 *   TradeSelectEvent  → clean up previous funding → fund new recipe slots
 *   Result click      → confirm bank deduction (already reserved); schedule re-fund
 *   Slot 0/1 click    → block to prevent player from stealing bank-funded items
 *   InventoryClose    → remove funded items from slots, refund reservation
 *   PlayerQuit        → refund reservation (no merchant access needed)
 *   plugin disable    → cleanupAll() called by EmeraldVault.onDisable()
 *
 * Balance flow: balance is debited on funding as a reservation; the reservation is
 * either confirmed (trade completes → funded[] zeroed, log written) or refunded
 * (cleanup path → funded[] removed, balance restored).
 */
public class BankFundedTradesListener implements Listener {

    private final EmeraldVault plugin;

    // Per player: emeralds physically placed in merchant slot [0] and [1].
    // Bank-funded entries are live reservations already deducted from bank balance.
    private final Map<UUID, TradeSession> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, SelectionClick> selectionClicks = new ConcurrentHashMap<>();

    public BankFundedTradesListener(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    // ── Trade selected ────────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.NORMAL)
    public void onTradeSelect(TradeSelectEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getInventory() instanceof MerchantInventory merchant)) return;

        int requestedTrades = selectedTradeClicks(player.getUniqueId(), event.getIndex());

        cleanupSession(player, merchant);

        if (!isEligible(player)) return;

        MerchantRecipe recipe = getSelectedRecipe(event);
        if (recipe != null) {
            fundSlots(player, merchant, recipe, requestedTrades);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onResultClickPrepare(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getClickedInventory() instanceof MerchantInventory merchant)) return;
        if (event.getSlotType() != InventoryType.SlotType.RESULT) return;
        if (!event.isShiftClick()) return;
        if (!isEligible(player)) return;

        MerchantRecipe recipe = merchant.getSelectedRecipe();
        if (recipe == null || recipe.getUses() >= recipe.getMaxUses()) return;

        cleanupSession(player, merchant);
        fundSlots(player, merchant, recipe, Integer.MAX_VALUE);
    }

    private int selectedTradeClicks(UUID uuid, int recipeIndex) {
        long now = System.currentTimeMillis();
        SelectionClick previous = selectionClicks.get(uuid);
        int clicks = previous != null && previous.recipeIndex() == recipeIndex && now - previous.timeMillis() <= 1500
                ? Math.min(64, previous.clicks() + 1)
                : 1;
        selectionClicks.put(uuid, new SelectionClick(recipeIndex, clicks, now));
        return clicks;
    }

    // ── Confirm bank deduction after other plugins have allowed the result click ──

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onResultClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getClickedInventory() instanceof MerchantInventory merchant)) return;
        if (event.getSlotType() != InventoryType.SlotType.RESULT) return;

        TradeSession session = sessions.get(player.getUniqueId());
        if (session == null || session.isEmpty()) return;

        MerchantRecipe recipe = merchant.getSelectedRecipe();
        if (recipe == null || recipe.getUses() >= recipe.getMaxUses()) return;

        // Vanilla consumes inputs after this event. Settle next tick so shift-click
        // only charges the bank for trades that actually completed.
        plugin.getServer().getScheduler().runTask(plugin, () -> finalizeTrade(player));
    }

    // ── Block removal of bank-funded items from merchant input slots ──────────

    @EventHandler(priority = EventPriority.LOW)
    public void onSlotClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getClickedInventory() instanceof MerchantInventory)) return;

        TradeSession session = sessions.get(player.getUniqueId());
        if (session == null) return;

        int slot = event.getSlot();
        if (slot < 0) return;

        if ((slot == 0 && session.isManagedSlot(0)) || (slot == 1 && session.isManagedSlot(1))) {
            event.setCancelled(true);
        }
    }

    // ── Inventory close: remove funded items, refund reservation ─────────────

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (!(event.getInventory() instanceof MerchantInventory merchant)) return;
        cleanupSession(player, merchant);
    }

    // ── Player quit: refund reservation without slot access ──────────────────

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        TradeSession session = sessions.remove(player.getUniqueId());
        selectionClicks.remove(player.getUniqueId());
        if (session == null) return;

        long total = session.totalBankFunded();
        long playerMoved = session.totalPlayerMoved();

        if (total > 0) {
            BankAccount account = plugin.getBankManager().getAccount(player);
            account.setBalance(account.getBalance() + total);
            plugin.getBankManager().saveAccount(account);
        }
        if (playerMoved > 0) {
            giveOrDrop(player, playerMoved);
        }
    }

    // ── Called by EmeraldVault.onDisable() ────────────────────────────────────

    public void cleanupAll() {
        for (Map.Entry<UUID, TradeSession> entry : sessions.entrySet()) {
            TradeSession session = entry.getValue();
            long total = session.totalBankFunded();
            if (total > 0) {
                BankAccount account = plugin.getBankManager().getAccount(entry.getKey());
                if (account != null) {
                    account.setBalance(account.getBalance() + total);
                    plugin.getBankManager().saveAccount(account);
                }
            }

            Player player = plugin.getServer().getPlayer(entry.getKey());
            long playerMoved = session.totalPlayerMoved();
            if (player != null && playerMoved > 0) {
                giveOrDrop(player, playerMoved);
            }
        }
        sessions.clear();
        selectionClicks.clear();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private boolean isEligible(Player player) {
        if (!plugin.getConfigManager().isWorldAllowed(player)) return false;
        if (!plugin.getConfigManager().isBankFundedTradesEnabled()) return false;
        BankAccount account = plugin.getBankManager().getAccount(player);
        if (!plugin.getConfigManager().hasUnlock(account.getLevel(), "BANK_FUNDED_TRADES")) return false;
        return account.isBankFundedEnabled();
    }

    /**
     * Places bank emeralds into merchant input slots to cover the shortfall the player
     * cannot provide from inventory. Player's own emeralds (in slot or inventory) are
     * counted first; bank covers the remainder up to 64 per slot.
     *
     * Deducts the funded amount from bank balance as a reservation.
     */
    private void fundSlots(Player player, MerchantInventory merchant, MerchantRecipe recipe, int requestedTrades) {
        if (recipe.getUses() >= recipe.getMaxUses()) return;

        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        List<ItemStack> ingredients = recipe.getIngredients();
        BankAccount account = plugin.getBankManager().getAccount(player);

        TradeSession plan = planFunding(player, merchant, recipe, requestedTrades);
        if (plan == null || plan.isEmpty()) return;

        if (plan.totalPlayerMoved() > 0) {
            ItemCounter.removeFromInventory(player, currency, plan.totalPlayerMoved(),
                    plugin, plugin.getConfigManager().isBankVerifiedCurrencyEnabled());
        }

        for (int i = 0; i < 2; i++) {
            long add = plan.playerMoved[i] + plan.bankFunded[i];
            if (add <= 0) continue;

            ItemStack inSlot = merchant.getItem(i);
            int current = inSlot != null && inSlot.getType() == currency ? inSlot.getAmount() : 0;
            merchant.setItem(i, new ItemStack(currency, current + (int) add));
        }
        sessions.put(player.getUniqueId(), plan);

        if (plan.totalBankFunded() > 0) {
            account.setBalance(account.getBalance() - plan.totalBankFunded());
            plugin.getBankManager().saveAccount(account);
        }
    }

    private TradeSession planFunding(Player player, MerchantInventory merchant, MerchantRecipe recipe, int requestedTrades) {
        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        int remainingUses = Math.max(0, recipe.getMaxUses() - recipe.getUses());
        int maxTradeCount = Math.min(Math.min(remainingUses, currency.getMaxStackSize()), Math.max(1, requestedTrades));

        for (int trades = maxTradeCount; trades >= 1; trades--) {
            TradeSession plan = planFundingForTrades(player, merchant, recipe, trades);
            if (plan != null) return plan;
        }
        return null;
    }

    private TradeSession planFundingForTrades(Player player, MerchantInventory merchant, MerchantRecipe recipe, int trades) {
        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        List<ItemStack> ingredients = recipe.getIngredients();
        BankAccount account = plugin.getBankManager().getAccount(player);
        long availableBank = account.getBalance();
        long availablePlayer = ItemCounter.countInInventory(player, currency,
                plugin, plugin.getConfigManager().isBankVerifiedCurrencyEnabled());
        long totalPlayerMoved = 0;
        long totalNewFunded = 0;
        TradeSession plan = new TradeSession();

        for (int i = 0; i < Math.min(ingredients.size(), 2); i++) {
            ItemStack ingredient = ingredients.get(i);
            if (ingredient == null || ingredient.getType() != currency) continue;

            ItemStack inSlot = merchant.getItem(i);
            if (inSlot != null && !inSlot.getType().isAir() && inSlot.getType() != currency) return null;

            int current = inSlot != null && inSlot.getType() == currency ? inSlot.getAmount() : 0;
            long needed = (long) ingredient.getAmount() * trades;
            if (needed > currency.getMaxStackSize()) return null;

            long missing = needed - current;
            if (missing <= 0) continue;

            long fromPlayer = Math.min(missing, availablePlayer - totalPlayerMoved);
            missing -= fromPlayer;

            long fromBank = Math.min(missing, availableBank - totalNewFunded);
            fromBank = Math.min(fromBank, currency.getMaxStackSize() - current - fromPlayer);
            missing -= fromBank;

            if (missing > 0) return null;

            plan.playerMoved[i] = fromPlayer;
            plan.bankFunded[i] = fromBank;
            totalPlayerMoved += fromPlayer;
            totalNewFunded += fromBank;
        }

        return plan.isEmpty() ? null : plan;
    }

    /**
     * Removes bank-funded items from merchant slots and refunds the reservation to
     * the bank balance. Called on trade-select change, inventory close, and disable.
     */
    private void cleanupSession(Player player, MerchantInventory merchant) {
        TradeSession session = sessions.remove(player.getUniqueId());
        if (session == null) return;

        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        long totalRefund = 0;
        long totalReturn = 0;

        for (int i = 0; i < 2; i++) {
            long managed = session.bankFunded[i] + session.playerMoved[i];
            if (managed <= 0) continue;
            totalRefund += session.bankFunded[i];

            ItemStack inSlot = merchant.getItem(i);
            if (inSlot != null && inSlot.getType() == currency) {
                int removed = (int) Math.min(inSlot.getAmount(), managed);
                int remaining = inSlot.getAmount() - removed;
                merchant.setItem(i, remaining > 0 ? new ItemStack(currency, remaining) : null);
                totalReturn += Math.min(session.playerMoved[i], removed);
            }
        }

        if (totalRefund > 0) {
            BankAccount account = plugin.getBankManager().getAccount(player);
            account.setBalance(account.getBalance() + totalRefund);
            plugin.getBankManager().saveAccount(account);
        }
        if (totalReturn > 0) {
            giveOrDrop(player, totalReturn);
        }
    }

    private void reFund(Player player) {
        if (!player.isOnline()) return;
        if (!(player.getOpenInventory().getTopInventory() instanceof MerchantInventory merchant)) return;
        if (!isEligible(player)) return;
        MerchantRecipe recipe = merchant.getSelectedRecipe();
        if (recipe != null) {
            fundSlots(player, merchant, recipe, 1);
        }
    }

    private void finalizeTrade(Player player) {
        if (!player.isOnline()) return;
        if (!(player.getOpenInventory().getTopInventory() instanceof MerchantInventory merchant)) return;

        TradeSession session = sessions.remove(player.getUniqueId());
        if (session == null) return;

        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        long bankConsumed = 0;
        long bankRefund = 0;
        long playerReturn = 0;

        for (int i = 0; i < 2; i++) {
            long managed = session.bankFunded[i] + session.playerMoved[i];
            if (managed <= 0) continue;

            ItemStack inSlot = merchant.getItem(i);
            int current = inSlot != null && inSlot.getType() == currency ? inSlot.getAmount() : 0;
            long remainingManaged = Math.min(current, managed);
            long consumedManaged = managed - remainingManaged;

            long playerConsumed = Math.min(session.playerMoved[i], consumedManaged);
            long bankSlotConsumed = Math.min(session.bankFunded[i], Math.max(0, consumedManaged - playerConsumed));
            bankConsumed += bankSlotConsumed;
            bankRefund += session.bankFunded[i] - bankSlotConsumed;
            playerReturn += session.playerMoved[i] - playerConsumed;

            if (remainingManaged > 0 && inSlot != null && inSlot.getType() == currency) {
                int remaining = (int) Math.max(0, current - remainingManaged);
                merchant.setItem(i, remaining > 0 ? new ItemStack(currency, remaining) : null);
            }
        }

        if (bankRefund > 0) {
            BankAccount account = plugin.getBankManager().getAccount(player);
            account.setBalance(account.getBalance() + bankRefund);
            plugin.getBankManager().saveAccount(account);
        }
        if (playerReturn > 0) {
            giveOrDrop(player, playerReturn);
        }

        if (bankConsumed > 0) {
            Sounds.buy(player);
            String boughtItem = formatTradeResult(merchant);
            plugin.getDatabase().logTransaction(new Transaction(
                    player.getUniqueId(), Transaction.Type.BANK_FUNDED_TRADE, bankConsumed,
                    System.currentTimeMillis() / 1000, boughtItem
            ));
            player.sendMessage(plugin.getConfigManager().msg("bank-funded-trade")
                    .replace("{amount}", plugin.getConfigManager().formatAmount(bankConsumed)));
        }

        reFund(player);
    }

    private MerchantRecipe getSelectedRecipe(TradeSelectEvent event) {
        try {
            return event.getMerchant().getRecipe(event.getIndex());
        } catch (IndexOutOfBoundsException ex) {
            return event.getInventory().getSelectedRecipe();
        }
    }

    private String formatTradeResult(MerchantInventory merchant) {
        MerchantRecipe recipe = merchant.getSelectedRecipe();
        ItemStack result = recipe != null ? recipe.getResult() : merchant.getItem(2);
        if (result == null || result.getType().isAir()) return null;

        String name;
        ItemMeta meta = result.getItemMeta();
        if (meta != null && meta.hasDisplayName()) {
            name = meta.getDisplayName();
        } else {
            name = result.getType().name().replace("_", " ").toLowerCase();
        }
        return result.getAmount() > 1 ? result.getAmount() + "x " + name : name;
    }

    private void giveOrDrop(Player player, long amount) {
        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        long remaining = amount;
        while (remaining > 0) {
            int batch = (int) Math.min(remaining, currency.getMaxStackSize());
            ItemStack stack = new ItemStack(currency, batch);
            if (plugin.getConfigManager().isBankVerifiedCurrencyEnabled()) {
                ItemCounter.markVerifiedCurrency(stack, plugin);
            }
            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(stack);
            for (ItemStack leftover : leftovers.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            remaining -= batch;
        }
    }

    private record SelectionClick(int recipeIndex, int clicks, long timeMillis) {}

    private static final class TradeSession {
        private final long[] bankFunded = new long[]{0, 0};
        private final long[] playerMoved = new long[]{0, 0};

        private boolean isManagedSlot(int slot) {
            return bankFunded[slot] > 0 || playerMoved[slot] > 0;
        }

        private boolean isEmpty() {
            return totalBankFunded() <= 0 && totalPlayerMoved() <= 0;
        }

        private long totalBankFunded() {
            return bankFunded[0] + bankFunded[1];
        }

        private long totalPlayerMoved() {
            return playerMoved[0] + playerMoved[1];
        }

        private void clear() {
            bankFunded[0] = 0;
            bankFunded[1] = 0;
            playerMoved[0] = 0;
            playerMoved[1] = 0;
        }
    }
}
