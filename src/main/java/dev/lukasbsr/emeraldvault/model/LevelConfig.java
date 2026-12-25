package dev.lukasbsr.emeraldvault.model;

import org.bukkit.Material;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public class LevelConfig {

    private final int level;
    private final long bankCap;
    private final long interestAccountCap;
    private final double onlineInterestRate;
    private final double offlineInterestRate;
    private final long upgradeCostEmeralds;
    private final Map<Material, Integer> upgradeCostItems;
    private final Map<String, Double> placeholderRequirements;
    private final Map<String, String> placeholderDisplayNames;
    private final List<String> unlocks;

    public LevelConfig(int level, long bankCap, long interestAccountCap,
                       double onlineInterestRate, double offlineInterestRate,
                       long upgradeCostEmeralds, Map<Material, Integer> upgradeCostItems,
                       Map<String, Double> placeholderRequirements,
                       Map<String, String> placeholderDisplayNames,
                       List<String> unlocks) {
        this.level = level;
        this.bankCap = bankCap;
        this.interestAccountCap = interestAccountCap;
        this.onlineInterestRate = onlineInterestRate;
        this.offlineInterestRate = offlineInterestRate;
        this.upgradeCostEmeralds = upgradeCostEmeralds;
        this.upgradeCostItems = upgradeCostItems != null ? Map.copyOf(upgradeCostItems) : Collections.emptyMap();
        this.placeholderRequirements = placeholderRequirements != null ? Map.copyOf(placeholderRequirements) : Collections.emptyMap();
        this.placeholderDisplayNames = placeholderDisplayNames != null ? Map.copyOf(placeholderDisplayNames) : Collections.emptyMap();
        this.unlocks = unlocks;
    }

    public int getLevel() { return level; }
    public long getBankCap() { return bankCap; }
    public long getInterestAccountCap() { return interestAccountCap; }
    public double getOnlineInterestRate() { return onlineInterestRate; }
    public double getOfflineInterestRate() { return offlineInterestRate; }
    public long getUpgradeCostEmeralds() { return upgradeCostEmeralds; }
    public Map<Material, Integer> getUpgradeCostItems() { return upgradeCostItems; }
    public Map<String, Double> getPlaceholderRequirements() { return placeholderRequirements; }
    public String getPlaceholderDisplayName(String placeholder) {
        return placeholderDisplayNames.getOrDefault(placeholder, placeholder);
    }
    public String getPlaceholderRequirement() { return placeholderRequirements.keySet().stream().findFirst().orElse(""); }
    public double getPlaceholderValue() { return placeholderRequirements.values().stream().findFirst().orElse(0.0); }
    public List<String> getUnlocks() { return unlocks; }
    public boolean hasUnlock(String feature) { return unlocks.contains(feature); }
}
