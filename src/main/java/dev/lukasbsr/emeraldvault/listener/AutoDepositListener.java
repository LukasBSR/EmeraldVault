package dev.lukasbsr.emeraldvault.listener;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.util.ItemCounter;
import dev.lukasbsr.emeraldvault.util.Sounds;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AutoDepositListener implements Listener {

    private static final long PICKUP_BATCH_DELAY_TICKS = 100L;

    private final EmeraldVault plugin;
    private final Map<UUID, PickupBatch> pickupBatches = new HashMap<>();

    public AutoDepositListener(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    // Let vanilla complete the trade, then move the emerald output from cursor/inventory to bank.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTradeResultClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!plugin.getConfigManager().isWorldAllowed(player)) return;
        if (!(event.getClickedInventory() instanceof MerchantInventory)) return;
        if (event.getSlotType() != InventoryType.SlotType.RESULT) return;

        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        ItemStack result = event.getCurrentItem();
        if (result == null || result.getType() != currency) return;
        if (plugin.getConfigManager().isBankVerifiedCurrencyEnabled()
                && !ItemCounter.isVerifiedCurrency(result, plugin)) return;
        if (!isAutoDepositEnabled(player)) return;

        long before = countCurrencyOnPlayer(player, currency);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;

            long gained = countCurrencyOnPlayer(player, currency) - before;
            if (gained <= 0) return;

            long deposited = plugin.getBankManager().depositVirtual(player, gained);
            if (deposited <= 0) return;

            removeCurrencyFromPlayer(player, currency, deposited);
            player.sendMessage(plugin.getConfigManager().msg("deposit-success")
                    .replace("{amount}", plugin.getConfigManager().formatAmount(deposited)));
            player.updateInventory();
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!plugin.getConfigManager().isWorldAllowed(player)) return;

        Item item = event.getItem();
        ItemStack stack = item.getItemStack();
        Material currency = plugin.getConfigManager().getCurrencyMaterial();
        if (!ItemCounter.matchesCurrency(stack, currency, plugin,
                plugin.getConfigManager().isBankVerifiedCurrencyEnabled())) return;
        if (!isAutoDepositEnabled(player)) return;

        int amount = stack.getAmount();
        long deposited = plugin.getBankManager().depositVirtual(player, amount, false);
        if (deposited <= 0) return;

        Sounds.autoCollect(player);
        queuePickupDeposit(player, deposited);

        if (deposited >= amount) {
            event.setCancelled(true);
            item.remove();
            return;
        }

        stack.setAmount((int) (amount - deposited));
        item.setItemStack(stack);
    }

    private void queuePickupDeposit(Player player, long deposited) {
        UUID uuid = player.getUniqueId();
        PickupBatch existing = pickupBatches.remove(uuid);
        long total = deposited;
        if (existing != null) {
            existing.task().cancel();
            total += existing.amount();
        }

        long finalTotal = total;
        BukkitTask task = plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                flushPickupDeposit(uuid), PICKUP_BATCH_DELAY_TICKS);
        pickupBatches.put(uuid, new PickupBatch(finalTotal, task));
    }

    private void flushPickupDeposit(UUID uuid) {
        PickupBatch batch = pickupBatches.remove(uuid);
        if (batch == null || batch.amount() <= 0) return;

        plugin.getBankManager().logDepositTransaction(uuid, batch.amount());
        Player player = plugin.getServer().getPlayer(uuid);
        if (player != null && player.isOnline()) {
            player.sendMessage(plugin.getConfigManager().msg("deposit-success")
                    .replace("{amount}", plugin.getConfigManager().formatAmount(batch.amount())));
        }
    }

    public void flushPickupDeposits() {
        for (UUID uuid : new java.util.ArrayList<>(pickupBatches.keySet())) {
            PickupBatch batch = pickupBatches.get(uuid);
            if (batch != null) batch.task().cancel();
            flushPickupDeposit(uuid);
        }
    }

    private boolean isAutoDepositEnabled(Player player) {
        if (!plugin.getConfigManager().isAutoDepositFeatureEnabled()) return false;
        BankAccount account = plugin.getBankManager().getAccount(player);
        return account.isAutoDepositEnabled();
    }

    private long countCurrencyOnPlayer(Player player, Material currency) {
        long total = 0;
        boolean requireVerified = plugin.getConfigManager().isBankVerifiedCurrencyEnabled();
        ItemStack cursor = player.getItemOnCursor();
        if (ItemCounter.matchesCurrency(cursor, currency, plugin, requireVerified)) total += cursor.getAmount();
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (ItemCounter.matchesCurrency(item, currency, plugin, requireVerified)) total += item.getAmount();
        }
        return total;
    }

    private void removeCurrencyFromPlayer(Player player, Material currency, long amount) {
        long remaining = amount;
        boolean requireVerified = plugin.getConfigManager().isBankVerifiedCurrencyEnabled();

        ItemStack cursor = player.getItemOnCursor();
        if (ItemCounter.matchesCurrency(cursor, currency, plugin, requireVerified)) {
            int take = (int) Math.min(cursor.getAmount(), remaining);
            cursor.setAmount(cursor.getAmount() - take);
            player.setItemOnCursor(cursor.getAmount() > 0 ? cursor : null);
            remaining -= take;
        }

        if (remaining <= 0) return;

        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack item = contents[i];
            if (!ItemCounter.matchesCurrency(item, currency, plugin, requireVerified)) continue;

            int take = (int) Math.min(item.getAmount(), remaining);
            item.setAmount(item.getAmount() - take);
            contents[i] = item.getAmount() > 0 ? item : null;
            remaining -= take;
        }
        player.getInventory().setStorageContents(contents);
    }

    private record PickupBatch(long amount, BukkitTask task) {}
}
