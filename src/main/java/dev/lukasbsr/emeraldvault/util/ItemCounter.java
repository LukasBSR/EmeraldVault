package dev.lukasbsr.emeraldvault.util;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public class ItemCounter {

    public static long countInInventory(Player player, Material material) {
        return countInInventory(player, material, null, false);
    }

    public static long countInInventory(Player player, Material material, EmeraldVault plugin, boolean requireVerified) {
        long count = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (matchesCurrency(item, material, plugin, requireVerified)) count += item.getAmount();
        }
        return count;
    }

    public static void removeFromInventory(Player player, Material material, long amount) {
        removeFromInventory(player, material, amount, null, false);
    }

    public static void removeFromInventory(Player player, Material material, long amount, EmeraldVault plugin, boolean requireVerified) {
        long remaining = amount;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack item = contents[i];
            if (matchesCurrency(item, material, plugin, requireVerified)) {
                long take = Math.min(item.getAmount(), remaining);
                item.setAmount((int) (item.getAmount() - take));
                remaining -= take;
            }
        }
        player.getInventory().setContents(contents);
    }

    public static boolean addToInventory(Player player, Material material, long amount) {
        return addToInventory(player, material, amount, null, false);
    }

    public static boolean addToInventory(Player player, Material material, long amount, EmeraldVault plugin, boolean markVerified) {
        int stackSize = material.getMaxStackSize();
        long remaining = amount;

        long freeSpace = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null) freeSpace += stackSize;
            else if (canStackAddedCurrency(item, material, plugin, markVerified)) {
                freeSpace += (stackSize - item.getAmount());
            }
        }
        if (freeSpace < amount) return false;

        while (remaining > 0) {
            int batch = (int) Math.min(remaining, stackSize);
            ItemStack item = new ItemStack(material, batch);
            if (markVerified) markVerifiedCurrency(item, plugin);
            player.getInventory().addItem(item);
            remaining -= batch;
        }
        return true;
    }

    public static boolean matchesCurrency(ItemStack item, Material material, EmeraldVault plugin, boolean requireVerified) {
        if (item == null || item.getType() != material) return false;
        return !requireVerified || isVerifiedCurrency(item, plugin);
    }

    public static boolean isVerifiedCurrency(ItemStack item, EmeraldVault plugin) {
        if (plugin == null || item == null || !item.hasItemMeta()) return false;
        Byte verified = item.getItemMeta().getPersistentDataContainer()
                .get(verifiedKey(plugin), PersistentDataType.BYTE);
        return verified != null && verified == (byte) 1;
    }

    public static void markVerifiedCurrency(ItemStack item, EmeraldVault plugin) {
        if (plugin == null || item == null) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().set(verifiedKey(plugin), PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
    }

    private static boolean canStackAddedCurrency(ItemStack item, Material material, EmeraldVault plugin, boolean markVerified) {
        if (item == null || item.getType() != material) return false;
        return !markVerified || isVerifiedCurrency(item, plugin);
    }

    private static NamespacedKey verifiedKey(EmeraldVault plugin) {
        return new NamespacedKey(plugin, "currency_verified");
    }
}
