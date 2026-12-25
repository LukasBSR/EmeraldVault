package dev.lukasbsr.emeraldvault.config;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.LevelConfig;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.time.DayOfWeek;
import java.time.ZoneId;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class ConfigManager {

    private static final Set<String> VALID_UNLOCKS = Set.of(
            "DEPOSIT",
            "WITHDRAW",
            "BALANCE",
            "INTEREST",
            "TRANSFERS",
            "TRANSACTION_HISTORY",
            "AUTO_DEPOSIT_TOGGLE",
            "INTEREST_ACCOUNT",
            "BANK_FUNDED_TRADES"
    );

    private final EmeraldVault plugin;
    private Map<Integer, LevelConfig> levels;
    private FileConfiguration messages;
    private final List<String> validationWarnings = new ArrayList<>();

    public ConfigManager(EmeraldVault plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        validationWarnings.clear();
        plugin.reloadConfig();
        loadMessages();
        loadLevels();
        validateConfig();
    }

    private void loadMessages() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        messages = YamlConfiguration.loadConfiguration(file);

        // Merge in keys added by newer plugin versions so updated installs never show
        // "Missing message" for entries the user's messages.yml predates.
        InputStream defaultStream = plugin.getResource("messages.yml");
        if (defaultStream != null) {
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(defaultStream, StandardCharsets.UTF_8));
            messages.setDefaults(defaults);
            messages.options().copyDefaults(true);
        }
    }

    private void loadLevels() {
        levels = new LinkedHashMap<>();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("levels");
        if (sec == null) return;

        for (String key : sec.getKeys(false)) {
            int lvl;
            try {
                lvl = Integer.parseInt(key);
            } catch (NumberFormatException ex) {
                plugin.getLogger().warning("Config warning: levels." + key + " is not a whole number and was skipped.");
                continue;
            }
            ConfigurationSection ls = sec.getConfigurationSection(key);
            if (ls == null) continue;

            levels.put(lvl, new LevelConfig(
                    lvl,
                    ls.getLong("bank-cap", 100),
                    ls.getLong("savings-cap", ls.getLong("interest-account-cap", 0)),
                    ls.getDouble("online-interest-rate", 0),
                    ls.getDouble("offline-interest-rate", 0),
                    ls.getLong("upgrade-cost-currency", ls.getLong("upgrade-cost-emeralds", 0)),
                    loadUpgradeCostItems(ls),
                    loadPlaceholderRequirements(ls),
                    loadPlaceholderDisplayNames(ls),
                    loadUnlocks(ls)
            ));
        }
    }

    private List<String> loadUnlocks(ConfigurationSection levelSection) {
        return levelSection.getStringList("unlocks").stream()
                .filter(unlock -> unlock != null && !unlock.isBlank())
                .toList();
    }

    private Map<Material, Integer> loadUpgradeCostItems(ConfigurationSection levelSection) {
        Map<Material, Integer> items = new LinkedHashMap<>();

        ConfigurationSection multi = levelSection.getConfigurationSection("upgrade-cost-items");
        if (multi != null) {
            List<String> materialNames = multi.getStringList("items");
            List<Integer> amounts = multi.getIntegerList("amounts");
            for (int i = 0; i < materialNames.size(); i++) {
                Material material = Material.matchMaterial(materialNames.get(i));
                int amount = i < amounts.size() ? amounts.get(i) : 1;
                if (material != null && amount > 0) {
                    items.merge(material, amount, Integer::sum);
                }
            }
        }

        String oldItem = levelSection.getString("upgrade-cost-item", "");
        int oldAmount = levelSection.getInt("upgrade-cost-item-amount", 0);
        if (oldItem != null && !oldItem.isBlank() && oldAmount > 0) {
            Material material = Material.matchMaterial(oldItem);
            if (material != null) items.merge(material, oldAmount, Integer::sum);
        }

        return items;
    }

    private Map<String, Double> loadPlaceholderRequirements(ConfigurationSection levelSection) {
        Map<String, Double> requirements = new LinkedHashMap<>();

        ConfigurationSection multi = levelSection.getConfigurationSection("placeholder-requirements");
        if (multi != null) {
            List<String> placeholders = multi.getStringList("placeholders");
            List<Double> values = getDoubleList(multi, "values");
            for (int i = 0; i < placeholders.size(); i++) {
                String placeholder = placeholders.get(i);
                double value = i < values.size() ? values.get(i) : 0;
                if (placeholder != null && !placeholder.isBlank()) {
                    requirements.put(placeholder, value);
                }
            }
        }

        String oldPlaceholder = levelSection.getString("placeholder-requirement", "");
        double oldValue = levelSection.getDouble("placeholder-value", 0);
        if (oldPlaceholder != null && !oldPlaceholder.isBlank()) {
            requirements.putIfAbsent(oldPlaceholder, oldValue);
        }

        return requirements;
    }

    private Map<String, String> loadPlaceholderDisplayNames(ConfigurationSection levelSection) {
        Map<String, String> displayNames = new LinkedHashMap<>();

        ConfigurationSection multi = levelSection.getConfigurationSection("placeholder-requirements");
        if (multi != null) {
            List<String> placeholders = multi.getStringList("placeholders");
            List<String> names = multi.getStringList("display-names");
            for (int i = 0; i < placeholders.size(); i++) {
                String placeholder = placeholders.get(i);
                String displayName = i < names.size() ? names.get(i) : placeholder;
                if (placeholder != null && !placeholder.isBlank()
                        && displayName != null && !displayName.isBlank()) {
                    displayNames.put(placeholder, displayName);
                }
            }
        }

        return displayNames;
    }

    private List<Double> getDoubleList(ConfigurationSection section, String path) {
        List<Double> values = new ArrayList<>();
        for (Object raw : section.getList(path, List.of())) {
            if (raw instanceof Number number) {
                values.add(number.doubleValue());
                continue;
            }
            try {
                values.add(Double.parseDouble(String.valueOf(raw)));
            } catch (NumberFormatException ignored) {
                values.add(0.0);
            }
        }
        return values;
    }

    public LevelConfig getLevelConfig(int level) {
        return levels.get(level);
    }

    public int getMaxLevel() {
        return levels.isEmpty() ? 1 : Collections.max(levels.keySet());
    }

    public Map<Integer, LevelConfig> getAllLevels() {
        return Collections.unmodifiableMap(levels);
    }

    public Material getCurrencyMaterial() {
        return Material.EMERALD;
    }

    public boolean isBankVerifiedCurrencyEnabled() {
        return plugin.getConfig().getBoolean("currency.bank-verified-items", false);
    }

    public String getUpgradeCostSource() {
        return plugin.getConfig().getString("bank.upgrade-cost-source",
                plugin.getConfig().getString("upgrade-cost-source", "BANK_FIRST"));
    }

    public long getDefaultWithdrawAmount() {
        return Math.max(1, plugin.getConfig().getLong("bank.default-withdraw-amount", 64));
    }

    public boolean isBankSettingsGuiEnabled() {
        return plugin.getConfig().getBoolean("bank-gui.settings-enabled", true);
    }

    public int getTransactionHistoryPages() {
        return Math.max(1, plugin.getConfig().getInt("bank-gui.transaction-history-pages", 3));
    }

    public boolean isTransactionAutoPruneEnabled() {
        return plugin.getConfig().getBoolean("database.transaction-pruning.enabled", true);
    }

    public int getAutoPruneKeepNewestTransactions() {
        int visible = getTransactionHistoryPages() * 28;
        int extraPages = Math.max(0, plugin.getConfig().getInt("database.transaction-pruning.keep-extra-pages", 0));
        return Math.max(28, visible + (extraPages * 28));
    }

    public String getResetAllPassword() {
        return plugin.getConfig().getString("admin.resetall-password", "CONFIRM");
    }

    public List<String> getValidationWarnings() {
        return Collections.unmodifiableList(validationWarnings);
    }

    public boolean hasValidationWarnings() {
        return !validationWarnings.isEmpty();
    }

    public boolean isAutoDepositEnabledByDefault() {
        return isAutoDepositFeatureEnabled()
                && plugin.getConfig().getBoolean("auto-deposit.enabled-by-default", true);
    }

    public boolean isAutoDepositFeatureEnabled() {
        return plugin.getConfig().getBoolean("auto-deposit.enabled", true);
    }

    public boolean isWorldWhitelistEnabled() {
        return plugin.getConfig().getBoolean("world-whitelist.enabled", true);
    }

    public List<String> getWorldWhitelist() {
        return plugin.getConfig().getStringList("world-whitelist.worlds");
    }

    public boolean isWorldAllowed(String worldName) {
        if (!isWorldWhitelistEnabled()) return true;
        if (worldName == null || worldName.isBlank()) return false;
        return getWorldWhitelist().stream().anyMatch(worldName::equalsIgnoreCase);
    }

    public boolean isWorldAllowed(org.bukkit.entity.Player player) {
        return player != null && isWorldAllowed(player.getWorld().getName());
    }

    public boolean isPlayerAutoDepositToggleAllowed() {
        return isAutoDepositFeatureEnabled()
                && plugin.getConfig().getBoolean("auto-deposit.player-toggle-allowed", true);
    }

    public boolean isInterestEnabled() {
        return plugin.getConfig().getBoolean("interest.enabled", true);
    }

    public String getInterestPayoutMode() {
        return plugin.getConfig().getString("interest.payout.mode", "WEEKLY").toUpperCase(Locale.ROOT);
    }

    public ZoneId getInterestPayoutZone() {
        String zone = plugin.getConfig().getString("interest.payout.timezone", "UTC");
        try {
            return ZoneId.of(zone);
        } catch (Exception ex) {
            return ZoneId.of("UTC");
        }
    }

    public DayOfWeek getInterestPayoutDay() {
        String day = plugin.getConfig().getString("interest.payout.day", "FRIDAY");
        try {
            return DayOfWeek.valueOf(day.toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            return DayOfWeek.FRIDAY;
        }
    }

    public int getInterestPayoutHour() {
        int hour = plugin.getConfig().getInt("interest.payout.hour", 20);
        return Math.max(0, Math.min(23, hour));
    }

    public int getInterestPayoutMinute() {
        int minute = plugin.getConfig().getInt("interest.payout.minute", 0);
        return Math.max(0, Math.min(59, minute));
    }

    public boolean isMonthlyPayoutLastDay() {
        String monthly = plugin.getConfig().getString("interest.payout.monthly", "LAST_DAY");
        return !"FIRST_DAY".equalsIgnoreCase(monthly);
    }

    public double getRequiredOnlinePercent() {
        return Math.max(0, plugin.getConfig().getDouble("interest.required-online-percent", 0));
    }

    public long getMaxInterestPayout() {
        return plugin.getConfig().getLong("interest.max-payout", 500);
    }

    public String getInterestOverflowMode() {
        return plugin.getConfig().getString("savings.interest-overflow",
                plugin.getConfig().getString("interest.overflow", "SKIP")).toUpperCase(Locale.ROOT);
    }

    public boolean isInterestAccountEnabled() {
        return plugin.getConfig().getBoolean("savings.enabled",
                plugin.getConfig().getBoolean("interest-account.enabled", true));
    }

    public boolean isInterestAccountDelayEnabled() {
        return plugin.getConfig().getBoolean("savings.transfer-delay-enabled", true);
    }

    public long getInterestAccountDelayHours() {
        return plugin.getConfig().getLong("savings.transfer-delay-hours",
                plugin.getConfig().getLong("interest-account.transfer-delay-hours", 24));
    }

    public long getInterestAccountDelaySeconds() {
        if (!isInterestAccountDelayEnabled()) return 0;
        long override = plugin.getConfig().getLong("savings.transfer-delay-seconds",
                plugin.getConfig().getLong("interest-account.transfer-delay-seconds", 0));
        if (override > 0) return override;
        return getInterestAccountDelayHours() * 3600;
    }

    public boolean hasUnlock(int playerLevel, String feature) {
        for (int i = 1; i <= playerLevel; i++) {
            LevelConfig lc = levels.get(i);
            if (lc != null && lc.hasUnlock(feature)) return true;
        }
        return false;
    }

    public String getCurrencySymbol() {
        return plugin.getConfig().getString("currency.symbol", "em");
    }

    public String formatNumber(long amount) {
        String sepStr = plugin.getConfig().getString("formatting.thousands-separator", ",");
        char sep = sepStr.isEmpty() ? ',' : sepStr.charAt(0);
        String raw = String.valueOf(Math.abs(amount));
        StringBuilder sb = new StringBuilder();
        int start = raw.length() % 3;
        if (start > 0) sb.append(raw, 0, start);
        for (int i = start; i < raw.length(); i += 3) {
            if (sb.length() > 0) sb.append(sep);
            sb.append(raw, i, i + 3);
        }
        if (amount < 0) sb.insert(0, '-');
        return sb.toString();
    }

    public String formatAmount(long amount) {
        return formatNumber(amount) + " " + getCurrencySymbol();
    }

    public String formatCompactAmount(long amount) {
        return formatCompactNumber(amount) + " " + getCurrencySymbol();
    }

    public String formatCompactNumber(long amount) {
        long abs = Math.abs(amount);
        long unit = 1;
        String suffix = "";

        CompactUnit billions = getCompactUnit("billions", 1_000_000_000L, "b");
        CompactUnit millions = getCompactUnit("millions", 1_000_000L, "m");
        CompactUnit thousands = getCompactUnit("thousands", 1_000L, "k");

        if (billions.enabled() && abs >= billions.threshold()) {
            unit = billions.threshold();
            suffix = billions.suffix();
        } else if (millions.enabled() && abs >= millions.threshold()) {
            unit = millions.threshold();
            suffix = millions.suffix();
        } else if (thousands.enabled() && abs >= thousands.threshold()) {
            unit = thousands.threshold();
            suffix = thousands.suffix();
        }

        if (unit == 1) return formatNumber(amount);

        int decimalPlaces = Math.max(0, Math.min(2, plugin.getConfig().getInt("formatting.compact.decimals", 2)));
        long whole = abs / unit;
        String formatted;
        if (decimalPlaces == 0) {
            formatted = String.valueOf(whole);
        } else {
            long multiplier = decimalPlaces == 1 ? 10 : 100;
            long decimals = ((abs % unit) * multiplier) / unit;
            String decimalText = decimalPlaces == 1
                    ? String.valueOf(decimals)
                    : String.format(Locale.US, "%02d", decimals);
            decimalText = decimalText.replaceFirst("0+$", "");
            formatted = decimalText.isEmpty() ? String.valueOf(whole) : whole + "." + decimalText;
        }
        return (amount < 0 ? "-" : "") + formatted + suffix;
    }

    private CompactUnit getCompactUnit(String name, long defaultThreshold, String defaultSuffix) {
        String path = "formatting.compact." + name;
        if (plugin.getConfig().isConfigurationSection(path)) {
            long threshold = plugin.getConfig().getLong(path + ".threshold", defaultThreshold);
            String suffix = plugin.getConfig().getString(path + ".suffix", defaultSuffix);
            return new CompactUnit(threshold, suffix == null ? defaultSuffix : suffix);
        }
        return new CompactUnit(plugin.getConfig().getLong(path, defaultThreshold), defaultSuffix);
    }

    public boolean isTransfersEnabled() {
        return plugin.getConfig().getBoolean("transfers.enabled", true);
    }

    public boolean isBankFundedTradesEnabled() {
        return plugin.getConfig().getBoolean("villager-trading.bank-funded-inputs.enabled", true);
    }

    public boolean isBankFundedTradesPlayerToggleAllowed() {
        return plugin.getConfig().getBoolean("villager-trading.bank-funded-inputs.player-toggle-allowed", true);
    }

    public String msg(String key) {
        String msg = messages.getString("messages." + key, "&cMissing message: " + key);
        return colorize(msg);
    }

    public String adminMsg(String key) {
        return prefix() + msg(key);
    }

    public String prefix() {
        return colorize(messages.getString("messages.prefix", ""));
    }

    public String msgRaw(String key) {
        return colorize(messages.getString("messages." + key, "&cMissing message: " + key));
    }

    private String colorize(String s) {
        return s.replace("&", "§");
    }

    private void validateConfig() {
        String upgradeSource = getUpgradeCostSource().toUpperCase(Locale.ROOT);
        warnIf(!upgradeSource.equals("BANK_FIRST") && !upgradeSource.equals("HAND_FIRST"),
                "bank.upgrade-cost-source should be BANK_FIRST or HAND_FIRST.");

        warnIf(plugin.getConfig().getInt("bank-gui.transaction-history-pages", 3) < 1,
                "bank-gui.transaction-history-pages should be at least 1.");

        warnIf(getResetAllPassword() == null || getResetAllPassword().isBlank(),
                "admin.resetall-password is blank. Set a real password before using /emv resetall.");
        warnIf(isWorldWhitelistEnabled() && getWorldWhitelist().isEmpty(),
                "world-whitelist is enabled but no worlds are listed.");

        validateInterestConfig();
        validateSavingsConfig();
        validatePruningConfig();
        validateLevels();
    }

    private void validateInterestConfig() {
        String mode = getInterestPayoutMode();
        warnIf(!Set.of("HOURLY", "DAILY", "WEEKLY", "MONTHLY").contains(mode),
                "interest.payout.mode should be HOURLY, DAILY, WEEKLY, or MONTHLY.");

        String zone = plugin.getConfig().getString("interest.payout.timezone", "UTC");
        try {
            ZoneId.of(zone);
        } catch (Exception ex) {
            warn("interest.payout.timezone is invalid. Falling back to UTC.");
        }

        String day = plugin.getConfig().getString("interest.payout.day", "FRIDAY");
        try {
            DayOfWeek.valueOf(day.toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            warn("interest.payout.day is invalid. Falling back to FRIDAY.");
        }

        int hour = plugin.getConfig().getInt("interest.payout.hour", 20);
        int minute = plugin.getConfig().getInt("interest.payout.minute", 0);
        warnIf(hour < 0 || hour > 23, "interest.payout.hour should be 0-23.");
        warnIf(minute < 0 || minute > 59, "interest.payout.minute should be 0-59.");
        warnIf(mode.equals("HOURLY") && hour == 0 && minute == 0,
                "interest.payout HOURLY interval is 0h 0m. Use at least 1 minute.");

        String monthly = plugin.getConfig().getString("interest.payout.monthly", "LAST_DAY");
        warnIf(!monthly.equalsIgnoreCase("FIRST_DAY") && !monthly.equalsIgnoreCase("LAST_DAY"),
                "interest.payout.monthly should be FIRST_DAY or LAST_DAY.");

        double requiredOnline = plugin.getConfig().getDouble("interest.required-online-percent", 0);
        warnIf(requiredOnline < 0 || requiredOnline > 100,
                "interest.required-online-percent should be between 0 and 100.");
        warnIf(plugin.getConfig().getLong("interest.max-payout", 500) < 0,
                "interest.max-payout should be 0 or higher.");

        String overflow = getInterestOverflowMode();
        warnIf(!overflow.equals("SKIP") && !overflow.equals("PAY_TO_BANK"),
                "savings.interest-overflow should be SKIP or PAY_TO_BANK.");
    }

    private void validateSavingsConfig() {
        warnIf(plugin.getConfig().getLong("savings.transfer-delay-hours", 24) < 0,
                "savings.transfer-delay-hours should not be negative.");
        warnIf(plugin.getConfig().getLong("savings.transfer-delay-seconds", 0) < 0,
                "savings.transfer-delay-seconds should not be negative.");
    }

    private void validatePruningConfig() {
        warnIf(plugin.getConfig().getInt("database.transaction-pruning.keep-extra-pages", 0) < 0,
                "database.transaction-pruning.keep-extra-pages should not be negative.");
    }

    private void validateLevels() {
        if (levels.isEmpty()) {
            warn("No levels are configured. Add at least levels.1.");
            return;
        }
        warnIf(!levels.containsKey(1), "levels.1 is missing. New accounts expect level 1.");

        long previousBankCap = -1;
        long previousSavingsCap = -1;
        List<Integer> sorted = new ArrayList<>(levels.keySet());
        Collections.sort(sorted);
        for (int level : sorted) {
            LevelConfig cfg = levels.get(level);
            String path = "levels." + level;
            warnIf(cfg.getBankCap() < 0, path + ".bank-cap should not be negative.");
            warnIf(cfg.getInterestAccountCap() < 0, path + ".savings-cap should not be negative.");
            warnIf(previousBankCap >= 0 && cfg.getBankCap() < previousBankCap,
                    path + ".bank-cap is lower than the previous level.");
            warnIf(previousSavingsCap >= 0 && cfg.getInterestAccountCap() < previousSavingsCap,
                    path + ".savings-cap is lower than the previous level.");
            warnIf(cfg.getOnlineInterestRate() < 0, path + ".online-interest-rate should not be negative.");
            warnIf(cfg.getOfflineInterestRate() < 0, path + ".offline-interest-rate should not be negative.");
            warnIf(cfg.getUpgradeCostEmeralds() < 0, path + ".upgrade-cost-currency should not be negative.");
            for (String unlock : cfg.getUnlocks()) {
                warnIf(!VALID_UNLOCKS.contains(unlock), path + ".unlocks contains unknown unlock '" + unlock + "'.");
            }
            ConfigurationSection levelSection = plugin.getConfig().getConfigurationSection(path);
            validateUpgradeItems(path, levelSection);
            validatePlaceholderRequirements(path, levelSection);
            previousBankCap = cfg.getBankCap();
            previousSavingsCap = cfg.getInterestAccountCap();
        }
    }

    private void validateUpgradeItems(String path, ConfigurationSection levelSection) {
        if (levelSection == null) return;
        ConfigurationSection multi = levelSection.getConfigurationSection("upgrade-cost-items");
        if (multi == null) return;

        List<String> items = multi.getStringList("items");
        List<Integer> amounts = multi.getIntegerList("amounts");
        warnIf(amounts.size() < items.size(), path + ".upgrade-cost-items.amounts has fewer entries than items.");
        for (int i = 0; i < items.size(); i++) {
            String item = items.get(i);
            if (item == null || item.isBlank()) continue;
            warnIf(Material.matchMaterial(item) == null,
                    path + ".upgrade-cost-items.items contains invalid material '" + item + "'.");
            int amount = i < amounts.size() ? amounts.get(i) : 1;
            warnIf(amount <= 0, path + ".upgrade-cost-items.amounts contains non-positive amount for '" + item + "'.");
        }
    }

    private void validatePlaceholderRequirements(String path, ConfigurationSection levelSection) {
        if (levelSection == null) return;
        ConfigurationSection placeholders = levelSection.getConfigurationSection("placeholder-requirements");
        if (placeholders != null) {
            List<String> names = placeholders.getStringList("placeholders");
            List<Double> values = getDoubleList(placeholders, "values");
            warnIf(values.size() < names.size(), path + ".placeholder-requirements.values has fewer entries than placeholders.");
            for (int i = 0; i < names.size(); i++) {
                String placeholder = names.get(i);
                if (placeholder == null || placeholder.isBlank()) continue;
                double value = i < values.size() ? values.get(i) : 0;
                warnIf(value < 0,
                        path + ".placeholder-requirements.values contains a negative value for '" + placeholder + "'.");
                validatePlaceholderResolves(path, placeholder);
            }
        }
    }

    private void validatePlaceholderResolves(String path, String placeholder) {
        if (plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) return;
        org.bukkit.entity.Player sample = plugin.getServer().getOnlinePlayers().stream().findFirst().orElse(null);
        if (sample == null) return;
        String resolved = me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(sample, placeholder);
        warnIf(resolved.equals(placeholder),
                path + ".placeholder-requirements placeholder '" + placeholder + "' was not found by PlaceholderAPI.");
    }

    private void warnIf(boolean condition, String message) {
        if (condition) warn(message);
    }

    private void warn(String message) {
        validationWarnings.add(message);
        plugin.getLogger().warning("Config warning: " + message);
    }

    private record CompactUnit(long threshold, String suffix) {
        boolean enabled() {
            return threshold > 0;
        }
    }
}
