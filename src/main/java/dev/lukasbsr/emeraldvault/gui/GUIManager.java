package dev.lukasbsr.emeraldvault.gui;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.LevelConfig;
import dev.lukasbsr.emeraldvault.model.PendingSavingsTransfer;
import dev.lukasbsr.emeraldvault.model.Transaction;
import dev.lukasbsr.emeraldvault.util.ItemCounter;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class GUIManager {

    public static final String TITLE_MAIN             = "§6✦ §a§lEmerald§6§lVault";
    public static final String TITLE_ACCOUNT          = "§aYour Account";
    public static final String TITLE_DEPOSIT          = "§aDeposit Emeralds";
    public static final String TITLE_WITHDRAW         = "§cWithdraw Emeralds";
    public static final String TITLE_LEVELS           = "§5Bank Levels";
    public static final String TITLE_HISTORY          = "§7Transaction History";
    public static final String TITLE_SETTINGS         = "§8Bank Settings";
    public static final String TITLE_TRANSFER         = "§bTransfer";
    public static final String TITLE_AMOUNT_INPUT     = "§aEnter Amount";
    public static final String TITLE_SAVINGS          = "§6Savings Account";
    public static final String TITLE_SAVINGS_DEPOSIT  = "§6Deposit to Savings";
    public static final String TITLE_SAVINGS_WITHDRAW = "§6Withdraw from Savings";

    private static final int[] DISPLAY_SLOTS = {0, 1, 2, 3, 4, 5, 6, 7, 8};
    private static final Map<Integer, Integer> DIGIT_BUTTONS = Map.of(
            21, 1, 22, 2, 23, 3,
            30, 4, 31, 5, 32, 6,
            39, 7, 40, 8, 41, 9,
            49, 0
    );
    private static final String[] DIGIT_HEADS = {
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMWY4ODZkOWM0MGVmN2Y1MGMyMzg4MjQ3OTJjNDFmYmZiNTRmNjY1ZjE1OWJmMWJjYjBiMjdiM2VhZDM3M2IifX19",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYTBhMTllMjNkMjFmMmRiMDYzY2M1NWU5OWFlODc0ZGM4YjIzYmU3NzliZTM0ZTUyZTdjN2I5YTI1In19fQ==",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvY2M1OTZhNDFkYWVhNTFiZTJlOWZlYzdkZTJkODkwNjhlMmZhNjFjOWQ1N2E4YmRkZTQ0YjU1OTM3YjYwMzcifX19",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYjg1ZDRmZGE1NmJmZWI4NTEyNDQ2MGZmNzJiMjUxZGNhOGQxZGViNjU3ODA3MGQ2MTJiMmQzYWRiZjVhOCJ9fX0=",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMzg1MmEyNWZlNjljYTg2ZmI5ODJmYjNjYzdhYzk3OTNmNzM1NmI1MGI5MmNiMGUxOTNkNmI0NjMyYTliZDYyOSJ9fX0=",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzRlZTdkOTU0ZWIxNGE1Y2NkMzQ2MjY2MjMxYmY5YTY3MTY1MjdiNTliYmNkNzk1NmNlZjA0YTlkOWIifX19",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMjY4MmEzYWU5NDgzNzRlMDM3ZTNkN2RkNjg3ZDU5ZDE4NWRkMmNjOGZjMDlkZmViNDJmOThmOGQyNTllNWMzIn19fQ==",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNGVhMzBjMjRjNjBiM2JjMWFmNjU4ZWY2NjFiNzcxYzQ4ZDViOWM5ZTI4MTg4Y2Y5ZGU5ZjgzMjQyMmU1MTAifX19",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNjZhYmFmZDAyM2YyMzBlNDQ4NWFhZjI2ZTE5MzY4ZjU5ODBkNGYxNGE1OWZjYzZkMTFhNDQ2Njk5NDg5MiJ9fX0=",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOGQ3OTEwZTEwMzM0Zjg5MGE2MjU0ODNhYzBjODI0YjVlNGExYTRiMTVhOTU2MzI3YTNlM2FlNDU4ZDllYTQifX19"
    };
    private static final String CONFIRM_HEAD = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNjFkMGY4MmEyYTRjZGQ4NWY3OWY0ZDlkOTc5OGY5YzNhNWJjY2JlOWM3ZjJlMjdjNWZjODM2NjUxYThmM2Y0NSJ9fX0=";
    private static final String CANCEL_HEAD = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZWRmNWMyZjg5M2JkM2Y4OWNhNDA3MDNkZWQzZTQyZGQwZmJkYmE2ZjY3NjhjODc4OWFmZGZmMWZhNzhiZjYifX19";
    private static final String NEXT_HEAD = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMjY3MWM0YzA0MzM3YzM4YTVjN2YzMWE1Yzc1MWY5OTFlOTZjMDNkZjczMGNkYmVlOTkzMjA2NTVjMTlkIn19fQ==";
    private static final String PREVIOUS_HEAD = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOTM5NzExMjRiZTg5YWM3ZGM5YzkyOWZlOWI2ZWZhN2EwN2NlMzdjZTFkYTJkZjY5MWJmODY2MzQ2NzQ3N2M3In19fQ==";
    private static final String BACK_HEAD = CANCEL_HEAD;
    private static final String DEPOSIT_HEAD = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYmY2Yjg1ZjYyNjQ0NGRiZDViZGRmN2E1MjFmZTUyNzQ4ZmU0MzU2NGUwM2ZiZDM1YjZiNWU3OTdkZTk0MmQifX19";
    private static final String WITHDRAW_HEAD = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYjk0MzI2YjUzOGVkOTg5ODcxMGQ1OGU1NTI0NzI2ZjMxMzAzNzM0NDgzZDFlNTIzN2VlMzI1YThiYmU1MjE3In19fQ==";

    private final EmeraldVault plugin;
    private final AmountInputManager amountInputManager;
    private final Map<UUID, AmountKeypadSession> amountKeypads = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> upgradeNotifications = new ConcurrentHashMap<>();

    public GUIManager(EmeraldVault plugin) {
        this.plugin = plugin;
        this.amountInputManager = new AmountInputManager(plugin, this);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::updateSavingsCountdowns, 20L, 20L);
    }

    public void refreshOpenBankGuis() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Inventory top = player.getOpenInventory().getTopInventory();
            if (!(top.getHolder() instanceof BankGuiHolder holder)) continue;

            BankGuiHolder.Screen screen = holder.getScreen();
            int page = holder.getPage();
            BankGuiHolder.HistoryFilter filter = holder.getHistoryFilter();

            plugin.getServer().getScheduler().runTask(plugin, () -> {
                switch (screen) {
                    case MAIN -> openMain(player);
                    case ACCOUNT -> openAccount(player);
                    case DEPOSIT -> openDepositAmount(player);
                    case WITHDRAW -> openWithdrawAmount(player);
                    case LEVELS -> openLevels(player);
                    case HISTORY -> openHistory(player, page, filter);
                    case SETTINGS -> openSettings(player);
                    case TRANSFER -> openTransfer(player, page);
                    case AMOUNT_INPUT -> refreshAmountInput(player);
                    case SAVINGS -> openSavings(player);
                    case SAVINGS_DEPOSIT -> openSavingsDepositAmount(player);
                    case SAVINGS_WITHDRAW -> openSavingsWithdrawAmount(player);
                }
            });
        }
    }

    // ── Main GUI ──────────────────────────────────────────────────────────────

    public void openMain(Player player) {
        plugin.getBankManager().processDueSavingsTransfers(player);
        BankAccount account = plugin.getBankManager().getAccount(player);
        LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
        int maxLevel = plugin.getConfigManager().getMaxLevel();

        Inventory inv = Bukkit.createInventory(new BankGuiHolder(BankGuiHolder.Screen.MAIN), 36, TITLE_MAIN);
        fill(inv, glass());

        long cap = lvl != null ? lvl.getBankCap() : 0;
        long sCap = lvl != null ? lvl.getInterestAccountCap() : 0;
        inv.setItem(10, makeItem(Material.EMERALD, "§aYour Account",
                "§7Bank: §a" + fmt(account.getBalance()) + " §8/ §8" + fmtCap(cap),
                "§7Savings: §6" + fmt(account.getInterestBalance()) + " §8/ §8" + fmtCap(sCap),
                "§7Level: §5" + account.getLevel(),
                "",
                "§eClick to manage"
        ));

        int nextLevel = account.getLevel() + 1;
        LevelConfig next = plugin.getConfigManager().getLevelConfig(nextLevel);
        if (next != null && canAffordLevel(player, next)
                && upgradeNotifications.getOrDefault(player.getUniqueId(), 0) != nextLevel) {
            upgradeNotifications.put(player.getUniqueId(), nextLevel);
            dev.lukasbsr.emeraldvault.util.Sounds.upgrade(player);
            player.sendMessage(plugin.getConfigManager().prefix() + "§7Bank level §5" + nextLevel + " §7is available.");
        }
        List<String> lvlLore = new ArrayList<>();
        if (next != null) {
            long availableEmeralds = account.getBalance() + countCurrency(player);
            boolean emeraldsReady = availableEmeralds >= next.getUpgradeCostEmeralds();
            String emeraldColor = emeraldsReady ? "§e" : "§c";

            lvlLore.add("§8Upgrade cost");
            lvlLore.add("§8▸ §7Emeralds: " + emeraldColor + fmt(next.getUpgradeCostEmeralds()));
            for (Map.Entry<Material, Integer> entry : next.getUpgradeCostItems().entrySet()) {
                boolean itemReady = ItemCounter.countInInventory(player, entry.getKey()) >= entry.getValue();
                String itemColor = itemReady ? "§e" : "§d";
                lvlLore.add("§8▸ §7Item: " + itemColor + entry.getValue() + "x " + formatMaterial(entry.getKey()));
            }
            for (Map.Entry<String, Double> requirement : next.getPlaceholderRequirements().entrySet()) {
                boolean placeholderReady = hasPlaceholderRequirement(player, requirement.getKey(), requirement.getValue());
                String placeholderColor = placeholderReady ? "§e" : "§c";
                lvlLore.add("§8▸ §7" + next.getPlaceholderDisplayName(requirement.getKey()) + ": "
                        + placeholderColor
                        + formatWhole(requirement.getValue()));
            }
            lvlLore.add("");
            lvlLore.add("§eClick to view levels");
        } else {
            lvlLore.add("§a§lMax level reached!");
            lvlLore.add("");
            lvlLore.add("§eClick to view levels");
        }
        inv.setItem(12, makeItem(Material.NETHER_STAR,
                "§5Bank Level §d" + account.getLevel() + " §8/ §8" + maxLevel,
                lvlLore.toArray(String[]::new)));

        boolean historyUnlocked = plugin.getConfigManager().hasUnlock(account.getLevel(), "TRANSACTION_HISTORY");
        inv.setItem(14, historyUnlocked
                ? makeItem(Material.BOOK, "§7Transaction History", "§eClick to view")
                : makeItem(Material.RED_STAINED_GLASS_PANE, "§7Transaction History",
                        "§cLocked",
                        "§7Unlocks at level §5" + unlockLevelFor("TRANSACTION_HISTORY")));

        boolean savingsUnlocked = plugin.getConfigManager().isInterestAccountEnabled()
                && plugin.getConfigManager().hasUnlock(account.getLevel(), "INTEREST_ACCOUNT");
        if (savingsUnlocked) {
            List<PendingSavingsTransfer> pending = plugin.getBankManager().getPendingSavingsTransfers(player);
            List<String> savingsLore = new ArrayList<>();
            savingsLore.add("§7Savings: §6" + fmt(account.getInterestBalance()));
            savingsLore.add("§7Transfer delay: " + savingsDelayText());
            appendPendingTransfers(savingsLore, pending);
            savingsLore.add("");
            savingsLore.add("§eClick to manage");
            inv.setItem(16, applyInterestGlow(account, makeItem(Material.GOLD_INGOT,
                    "§6Savings Account",
                    savingsLore.toArray(String[]::new))));
        } else {
            int unlockAt = unlockLevelFor("INTEREST_ACCOUNT");
            inv.setItem(16, makeItem(Material.RED_STAINED_GLASS_PANE, "§6Savings Account",
                    "§cLocked",
                    unlockAt > 0 ? "§7Unlocks at level §5" + unlockAt : ""
            ));
        }

        boolean settingsEnabled = plugin.getConfigManager().isBankSettingsGuiEnabled();
        if (settingsEnabled) {
            inv.setItem(35, makeItem(Material.COMPARATOR, "§6Bank Settings",
                    "§7Manage personal bank options",
                    "",
                    "§eClick to open"
            ));
        }

        inv.setItem(31, makeItem(Material.BARRIER, "§cClose", "§7Close this menu"));

        player.openInventory(inv);
    }

    public void openAccount(Player player) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
        long cap = lvl != null ? lvl.getBankCap() : 0;
        long inHand = countCurrency(player);

        Inventory inv = Bukkit.createInventory(new BankGuiHolder(BankGuiHolder.Screen.ACCOUNT), 36,
                accountInventoryTitle(account));
        fill(inv, glass());

        inv.setItem(11, makeTextureHead(DEPOSIT_HEAD, "§aDeposit",
                "§7In hand: §f" + fmt(inHand),
                "§7Space in bank: §f" + fmt(Math.max(0, cap - account.getBalance())),
                "", "§eClick to open"
        ));
        inv.setItem(13, makeTextureHead(WITHDRAW_HEAD, "§cWithdraw",
                "§7Available: §f" + fmt(account.getBalance()),
                "", "§eClick to open"
        ));

        boolean transfersAvailable = plugin.getConfigManager().isTransfersEnabled()
                && plugin.getConfigManager().hasUnlock(account.getLevel(), "TRANSFERS");
        inv.setItem(15, transfersAvailable
                ? makePlayerHead(player, "§bTransfer",
                        "§7Send bank funds to another account",
                        "",
                        "§eClick to choose player")
                : makeItem(Material.RED_STAINED_GLASS_PANE, "§bTransfer",
                        "§cLocked",
                        plugin.getConfigManager().isTransfersEnabled()
                                ? "§7Unlocks at level §5" + unlockLevelFor("TRANSFERS")
                                : "§7Disabled by server config"));

        inv.setItem(31, makeBackHead("§7Back", "§7Return to main menu"));

        player.openInventory(inv);
    }

    // ── Deposit / Withdraw amount selection ───────────────────────────────────

    public void openDepositAmount(Player player) {
        openAmountGUI(player, "DEPOSIT");
    }

    public void openWithdrawAmount(Player player) {
        openAmountGUI(player, "WITHDRAW");
    }

    public void openAmountInput(Player player, String action) {
        openAmountInput(player, action, 0);
    }

    private void openAmountInput(Player player, String action, long amount) {
        amountKeypads.put(player.getUniqueId(), new AmountKeypadSession(action, Math.max(0, amount)));
        Inventory inv = Bukkit.createInventory(new BankGuiHolder(BankGuiHolder.Screen.AMOUNT_INPUT), 54, amountInputTitle(action));
        fill(inv, glass());

        inv.setItem(45, makeTextureHead(CANCEL_HEAD, "§cBack", "§7Return without entering an amount"));
        inv.setItem(53, makeTextureHead(CONFIRM_HEAD, "§aConfirm", "§7Enter a valid amount first"));

        for (Map.Entry<Integer, Integer> entry : DIGIT_BUTTONS.entrySet()) {
            int digit = entry.getValue();
            inv.setItem(entry.getKey(), makeDigitHead(digit, "§a" + digit, "§7Add digit"));
        }

        inv.setItem(19, makeItem(Material.LIME_STAINED_GLASS_PANE, "§a+64", "§7Add one stack"));
        inv.setItem(28, makeItem(Material.LIME_STAINED_GLASS_PANE, "§a+32", "§7Add half a stack"));
        inv.setItem(25, makeItem(Material.GOLD_BLOCK, "§6Max", "§7Use maximum amount"));
        inv.setItem(34, makeItem(Material.YELLOW_STAINED_GLASS_PANE, "§eHalf", "§7Use half of maximum"));
        inv.setItem(48, makeItem(Material.RED_STAINED_GLASS_PANE, "§cClear", "§7Reset to 0"));
        inv.setItem(50, makeItem(Material.ORANGE_STAINED_GLASS_PANE, "§6Backspace", "§7Remove last digit"));

        player.openInventory(inv);
        updateAmountInput(player);
    }

    public void handleAmountInputClick(Player player, int slot) {
        AmountKeypadSession session = amountKeypads.get(player.getUniqueId());
        if (session == null) {
            openMain(player);
            return;
        }

        long amount = session.amount();
        long max = maxAmountForAction(player, session.action());

        if (slot == 45) {
            amountKeypads.remove(player.getUniqueId());
            reopenAmountInputParent(player, session.action());
            return;
        }
        if (slot == 53) {
            if (amount > 0 && amount <= max) {
                amountKeypads.remove(player.getUniqueId());
                amountInputManager.submitInput(player, session.action(), amount);
            } else {
                dev.lukasbsr.emeraldvault.util.Sounds.error(player);
            }
            return;
        }
        long previous = amount;
        boolean overMax = false;
        if (DIGIT_BUTTONS.containsKey(slot)) {
            int digit = DIGIT_BUTTONS.get(slot);
            if (amount <= (Long.MAX_VALUE - digit) / 10) {
                long candidate = (amount * 10) + digit;
                overMax = candidate > max;
                amount = Math.min(max, candidate);
            } else {
                overMax = true;
                amount = max;
            }
        } else {
            switch (slot) {
                case 19 -> {
                    overMax = amount > max - 64;
                    amount = Math.min(max, safeAddAmount(amount, 64));
                }
                case 28 -> {
                    overMax = amount > max - 32;
                    amount = Math.min(max, safeAddAmount(amount, 32));
                }
                case 25 -> amount = max;
                case 34 -> amount = max / 2;
                case 48 -> amount = 0L;
                case 50 -> amount = amount / 10;
                default -> {
                    return;
                }
            }
        }

        if (amount == previous) {
            dev.lukasbsr.emeraldvault.util.Sounds.error(player);
        }

        amountKeypads.put(player.getUniqueId(), new AmountKeypadSession(session.action(), Math.max(0, amount)));
        updateAmountInput(player);
        if (overMax) {
            blinkAmountOverflow(player, amount);
        }
    }

    private void refreshAmountInput(Player player) {
        AmountKeypadSession session = amountKeypads.get(player.getUniqueId());
        if (session != null) openAmountInput(player, session.action(), session.amount());
    }

    private String amountInputTitle(String action) {
        if (action.startsWith("TRANSFER:")) {
            String targetName = "Player";
            try {
                UUID targetUuid = UUID.fromString(action.substring("TRANSFER:".length()));
                OfflinePlayer target = plugin.getServer().getOfflinePlayer(targetUuid);
                targetName = target.getName() != null ? target.getName() : targetUuid.toString().substring(0, 8);
            } catch (IllegalArgumentException ignored) {
                // Keep generic title if the stored transfer target is invalid.
            }
            return "§bTransfer §8→ §b" + targetName;
        }
        return switch (action) {
            case "DEPOSIT" -> "§aDeposit §8→ §aBank";
            case "WITHDRAW" -> "§cWithdraw §8← §aBank";
            case "SAVINGS_DEPOSIT" -> "§6Deposit §8→ §6Savings";
            case "SAVINGS_WITHDRAW" -> "§cWithdraw §8← §6Savings";
            default -> TITLE_AMOUNT_INPUT;
        };
    }

    private void updateAmountInput(Player player) {
        AmountKeypadSession session = amountKeypads.get(player.getUniqueId());
        if (session == null) return;

        Inventory inv = player.getOpenInventory().getTopInventory();
        long max = maxAmountForAction(player, session.action());
        long amount = Math.min(session.amount(), max);
        if (amount != session.amount()) {
            amountKeypads.put(player.getUniqueId(), new AmountKeypadSession(session.action(), amount));
        }

        String digits = amount > 0 ? String.valueOf(amount) : "";
        int start = Math.max(0, DISPLAY_SLOTS.length - digits.length());
        for (int i = 0; i < DISPLAY_SLOTS.length; i++) {
            int digitIndex = i - start;
            if (digitIndex >= 0 && digitIndex < digits.length()) {
                int digit = digits.charAt(digitIndex) - '0';
                inv.setItem(DISPLAY_SLOTS[i], makeDigitHead(digit, "§a" + digit, "§7Current amount"));
            } else {
                inv.setItem(DISPLAY_SLOTS[i], makeItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE, " "));
            }
        }

        inv.setItem(53, makeTextureHead(CONFIRM_HEAD, amount > 0 ? "§aConfirm" : "§8Confirm",
                "§7Amount: §a" + fmt(amount),
                "§7Maximum: §f" + fmt(max),
                "",
                amount > 0 ? "§eClick to continue" : "§8Enter an amount first"));
    }

    private void blinkAmountOverflow(Player player, long amount) {
        Inventory inv = player.getOpenInventory().getTopInventory();
        if (!(inv.getHolder() instanceof BankGuiHolder holder)
                || holder.getScreen() != BankGuiHolder.Screen.AMOUNT_INPUT) {
            return;
        }

        String digits = amount > 0 ? String.valueOf(amount) : "";
        int start = Math.max(0, DISPLAY_SLOTS.length - digits.length());
        for (int i = 0; i < start; i++) {
            inv.setItem(DISPLAY_SLOTS[i], makeItem(Material.RED_STAINED_GLASS_PANE, " "));
        }

        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Inventory top = player.getOpenInventory().getTopInventory();
            if (top.getHolder() instanceof BankGuiHolder current
                    && current.getScreen() == BankGuiHolder.Screen.AMOUNT_INPUT) {
                updateAmountInput(player);
            }
        }, 4L);
    }

    private long safeAddAmount(long amount, long add) {
        return amount > Long.MAX_VALUE - add ? Long.MAX_VALUE : amount + add;
    }

    private long maxAmountForAction(Player player, String action) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        if (action.startsWith("TRANSFER:")) return account.getBalance();

        return switch (action) {
            case "DEPOSIT" -> countCurrency(player);
            case "WITHDRAW" -> account.getBalance();
            case "SAVINGS_DEPOSIT" -> {
                LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
                long cap = lvl != null ? lvl.getInterestAccountCap() : 0;
                long pendingDeposits = plugin.getBankManager().getPendingSavingsAmount(
                        account.getPlayerUuid(), PendingSavingsTransfer.Type.DEPOSIT);
                yield Math.min(account.getBalance(), Math.max(0, cap - account.getInterestBalance() - pendingDeposits));
            }
            case "SAVINGS_WITHDRAW" -> {
                LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
                long bankCap = lvl != null ? lvl.getBankCap() : 0;
                long pendingWithdrawals = plugin.getBankManager().getPendingSavingsAmount(
                        account.getPlayerUuid(), PendingSavingsTransfer.Type.WITHDRAW);
                long bankSpace = Math.max(0, bankCap - account.getBalance() - pendingWithdrawals);
                yield Math.min(account.getInterestBalance(), bankSpace);
            }
            default -> 0;
        };
    }

    private void reopenAmountInputParent(Player player, String action) {
        if (action.startsWith("TRANSFER:")) {
            openTransfer(player);
            return;
        }
        switch (action) {
            case "DEPOSIT", "WITHDRAW" -> openAccount(player);
            case "SAVINGS_DEPOSIT", "SAVINGS_WITHDRAW" -> openSavings(player);
            default -> openMain(player);
        }
    }

    private void openAmountGUI(Player player, String action) {
        boolean isDeposit = action.equals("DEPOSIT");
        BankAccount account = plugin.getBankManager().getAccount(player);
        long total = isDeposit
                ? countCurrency(player)
                : account.getBalance();
        long half = total / 2;

        Inventory inv = Bukkit.createInventory(
                new BankGuiHolder(isDeposit ? BankGuiHolder.Screen.DEPOSIT : BankGuiHolder.Screen.WITHDRAW),
                27,
                isDeposit ? TITLE_DEPOSIT : TITLE_WITHDRAW
        );
        fill(inv, glass());

        inv.setItem(11, makeItem(Material.LIME_STAINED_GLASS_PANE, "§aAll",
                "§f" + fmt(total), "", "§eClick"));
        inv.setItem(13, makeItem(Material.YELLOW_STAINED_GLASS_PANE, "§eHalf",
                "§f" + fmt(half), "", "§eClick"));
        inv.setItem(15, makeItem(Material.PAPER, "§fCustom Amount",
                "§7Supports: §f1k§7, §f1.5k§7, §f1m", "", "§eClick"));

        inv.setItem(18, makeBackHead("§7Back", "§7Return to account"));

        player.openInventory(inv);
    }

    // ── Bank levels ──────────────────────────────────────────────────────────

    public void openLevels(Player player) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        List<Integer> levels = new ArrayList<>(plugin.getConfigManager().getAllLevels().keySet());
        Collections.sort(levels);

        int rows = Math.max(4, Math.min(6, (int) Math.ceil(levels.size() / 7.0) + 1));
        Inventory inv = Bukkit.createInventory(new BankGuiHolder(BankGuiHolder.Screen.LEVELS), rows * 9, TITLE_LEVELS);
        fill(inv, glass());

        List<Integer> slots = centeredContentSlots(rows, levels.size());
        for (int i = 0; i < levels.size() && i < slots.size(); i++) {
            int level = levels.get(i);
            LevelConfig cfg = plugin.getConfigManager().getLevelConfig(level);
            boolean owned = level <= account.getLevel();
            boolean next = level == account.getLevel() + 1;
            boolean affordable = next && canAffordLevel(player, cfg);

            Material mat;
            if (owned) {
                mat = Material.LIME_STAINED_GLASS_PANE;
            } else if (next && affordable) {
                mat = Material.YELLOW_STAINED_GLASS_PANE;
            } else if (next) {
                mat = Material.ORANGE_STAINED_GLASS_PANE;
            } else {
                mat = Material.RED_STAINED_GLASS_PANE;
            }

            List<String> lore = new ArrayList<>();
            if (cfg != null) {
                LevelConfig previous = plugin.getConfigManager().getLevelConfig(level - 1);
                long previousBankCap = previous != null ? previous.getBankCap() : 0;
                long previousSavingsCap = previous != null ? previous.getInterestAccountCap() : 0;
                boolean savingsVisible = (cfg.getInterestAccountCap() > 0 || previousSavingsCap > 0)
                        && plugin.getConfigManager().hasUnlock(level, "INTEREST_ACCOUNT");

                lore.add("§8Storage");
                lore.add(level == 1
                        ? "§8▸ §7Bank: §a" + fmtCap(cfg.getBankCap())
                        : "§8▸ §7Bank: §8" + fmtCap(previousBankCap) + " §8→ §a" + fmtCap(cfg.getBankCap()));
                if (savingsVisible) {
                    lore.add(level == 1
                            ? "§8▸ §7Savings: §6" + fmtCap(cfg.getInterestAccountCap())
                            : "§8▸ §7Savings: §8" + fmtCap(previousSavingsCap) + " §8→ §6" + fmtCap(cfg.getInterestAccountCap()));
                }
                if (plugin.getConfigManager().hasUnlock(level, "INTEREST")) {
                    lore.add("§8▸ §7Interest: §b" + cfg.getOnlineInterestRate() + "% §8/ §9" + cfg.getOfflineInterestRate() + "%");
                }
                if (!owned) {
                    long availableEmeralds = account.getBalance()
                            + countCurrency(player);
                    boolean emeraldsReady = next && availableEmeralds >= cfg.getUpgradeCostEmeralds();
                    String emeraldColor = emeraldsReady ? "§e" : "§c";

                    lore.add("");
                    lore.add("§8Cost");
                    lore.add("§8▸ §7Emeralds: " + emeraldColor + fmt(cfg.getUpgradeCostEmeralds()));
                    if (!cfg.getUpgradeCostItems().isEmpty()) {
                        for (Map.Entry<Material, Integer> entry : cfg.getUpgradeCostItems().entrySet()) {
                            boolean itemReady = next && ItemCounter.countInInventory(player, entry.getKey()) >= entry.getValue();
                            String itemColor = itemReady ? "§e" : "§d";
                            lore.add("§8▸ §7Item: " + itemColor + entry.getValue() + "x " + formatMaterial(entry.getKey()));
                        }
                    }
                    for (Map.Entry<String, Double> requirement : cfg.getPlaceholderRequirements().entrySet()) {
                        boolean placeholderReady = next && hasPlaceholderRequirement(player, requirement.getKey(), requirement.getValue());
                        String color = placeholderReady ? "§e" : "§c";
                        lore.add("§8▸ §7" + cfg.getPlaceholderDisplayName(requirement.getKey()) + ": "
                                + color + formatWhole(requirement.getValue()));
                    }
                }
                if (!cfg.getUnlocks().isEmpty()) {
                    lore.add("");
                    lore.add("§8Unlocks");
                    for (String unlock : displayUnlocks(cfg.getUnlocks())) lore.add("§8▸ §a" + formatUnlock(unlock));
                }
            }
            if (next && affordable) lore.add("§eClick to upgrade");

            inv.setItem(slots.get(i), makeItem(mat, "§5Level §d" + level, lore.toArray(String[]::new)));
        }

        inv.setItem(inv.getSize() - 5, makeBackHead("§7Back", "§7Return to main menu"));

        player.openInventory(inv);
    }

    // ── Transaction history ───────────────────────────────────────────────────

    public void openHistory(Player player) {
        openHistory(player, 0, BankGuiHolder.HistoryFilter.ALL);
    }

    public void openHistory(Player player, int page) {
        openHistory(player, page, BankGuiHolder.HistoryFilter.ALL);
    }

    public void openHistory(Player player, int page, BankGuiHolder.HistoryFilter filter) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        int pageSize = 28;
        Set<Transaction.Type> types = transactionTypes(filter);
        int configuredMaxPages = Math.max(1, plugin.getConfigManager().getTransactionHistoryPages());
        long transactionCount = plugin.getDatabase().countTransactions(account.getPlayerUuid(), types);
        int filterPages = Math.max(1, (int) Math.ceil(transactionCount / (double) pageSize));
        int maxPages = Math.min(configuredMaxPages, filterPages);
        int safePage = Math.max(0, Math.min(page, maxPages - 1));
        List<Transaction> txns = plugin.getDatabase().getRecentTransactions(account.getPlayerUuid(), types, pageSize, safePage * pageSize);
        String title = maxPages > 1
                ? TITLE_HISTORY + " §8(§f" + (safePage + 1) + " / " + maxPages + "§8)"
                : TITLE_HISTORY;

        int rows = 6;
        Inventory inv = Bukkit.createInventory(new BankGuiHolder(BankGuiHolder.Screen.HISTORY, safePage, filter), rows * 9, title);
        fill(inv, makeItem(Material.GRAY_STAINED_GLASS_PANE, " "));
        List<Integer> historySlots = borderedContentSlots(rows);
        for (int slot : historySlots) {
            inv.setItem(slot, makeItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                    "§7No transaction yet",
                    "§8Future history will appear here"));
        }

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                .withZone(ZoneId.systemDefault());
        List<PendingSavingsTransfer> pendingSavings = plugin.getBankManager()
                .getRawPendingSavingsTransfers(account.getPlayerUuid());

        for (int i = 0; i < txns.size() && i < historySlots.size(); i++) {
            Transaction t = txns.get(i);
            PendingSavingsTransfer pendingTransfer = findPendingSavingsTransfer(t, pendingSavings);
            Material mat = pendingTransfer != null ? Material.CLOCK : materialForTransaction(t.getType());
            String color = colorForTransaction(t.getType());
            String date = fmt.format(Instant.ofEpochSecond(t.getTimestamp()));

            List<String> lore = new ArrayList<>();
            lore.add("§7Amount: " + color + plugin.getConfigManager().formatCompactAmount(t.getAmount()));
            if (t.getRelatedPlayer() != null) {
                lore.add((t.getType() == Transaction.Type.BANK_FUNDED_TRADE ? "§7Item: §f" : "§7Player: §f") + t.getRelatedPlayer());
            }
            if (pendingTransfer != null) {
                long remaining = pendingTransfer.getUnlockTime() - (System.currentTimeMillis() / 1000);
                lore.add("§7Transfers in: §7" + formatTime(remaining));
            } else {
                lore.add("§7Date: §f" + date);
            }

            inv.setItem(historySlots.get(i), makeItem(mat, color + formatType(t.getType()), lore.toArray(String[]::new)));
        }

        int bottom = inv.getSize() - 9;
        if (maxPages > 1 && safePage > 0) {
            inv.setItem(bottom, makePreviousHead("§7Previous Page", "§7Page §f" + safePage));
        }
        inv.setItem(bottom + 4, makeBackHead("§7Back", "§7Return to main menu"));
        inv.setItem(bottom + 5, makeItem(Material.HOPPER, "§6Filter", filterLore(filter)));
        if (maxPages > 1 && safePage < maxPages - 1) {
            inv.setItem(bottom + 8, makeNextHead("§7Next Page", "§7Page §f" + (safePage + 2)));
        }

        player.openInventory(inv);
    }

    // ── Transfer targets ─────────────────────────────────────────────────────

    public void openTransfer(Player player) {
        openTransfer(player, 0);
    }

    public void openTransfer(Player player, int page) {
        List<BankAccount> targets = transferTargets(player);
        int rows = transferRowsForTargetCount(targets.size());
        int pageSize = transferContentSlots(rows).size();
        int maxPage = Math.max(0, (int) Math.ceil(targets.size() / (double) pageSize) - 1);
        int safePage = Math.max(0, Math.min(page, maxPage));

        Inventory inv = Bukkit.createInventory(new BankGuiHolder(BankGuiHolder.Screen.TRANSFER, safePage), rows * 9,
                maxPage > 0 ? TITLE_TRANSFER + " §8(§f" + (safePage + 1) + " / " + (maxPage + 1) + "§8)" : TITLE_TRANSFER);
        fill(inv, makeItem(Material.GRAY_STAINED_GLASS_PANE, " "));

        List<Integer> slots = transferContentSlots(rows);
        int start = safePage * pageSize;
        for (int i = 0; i < pageSize && start + i < targets.size(); i++) {
            BankAccount target = targets.get(start + i);
            OfflinePlayer offline = plugin.getServer().getOfflinePlayer(target.getPlayerUuid());
            String name = offline.getName() != null ? offline.getName() : target.getPlayerUuid().toString().substring(0, 8);
            LevelConfig targetLevel = plugin.getConfigManager().getLevelConfig(target.getLevel());
            long targetCap = targetLevel != null ? targetLevel.getBankCap() : 0;
            boolean canReceive = canReceiveTransfers(target);
            inv.setItem(slots.get(i), makePlayerHead(offline, "§b" + name,
                    "§7Level: §5" + target.getLevel(),
                    "§7Bank: §a" + fmt(target.getBalance()) + " §8/ §8" + fmtCap(targetCap),
                    "",
                    canReceive ? "§eClick to transfer" : "§cCannot receive transfers"
            ));
        }

        if (targets.isEmpty()) {
            inv.setItem(slots.get(slots.size() / 2), makeItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                    "§7No accounts found",
                    "§8Players appear here after their bank account exists"));
        }

        int bottom = inv.getSize() - 9;
        if (safePage > 0) inv.setItem(bottom, makePreviousHead("§7Previous Page"));
        inv.setItem(bottom + 4, makeBackHead("§7Back", "§7Return to account"));
        if (safePage < maxPage) inv.setItem(bottom + 8, makeNextHead("§7Next Page"));

        player.openInventory(inv);
    }

    public UUID transferTargetAtSlot(Player player, int slot, int page) {
        int rows = Math.max(1, player.getOpenInventory().getTopInventory().getSize() / 9);
        List<Integer> slots = transferContentSlots(rows);
        int index = slots.indexOf(slot);
        if (index < 0) return null;
        List<BankAccount> targets = transferTargets(player);
        int absolute = Math.max(0, page) * slots.size() + index;
        return absolute >= 0 && absolute < targets.size() ? targets.get(absolute).getPlayerUuid() : null;
    }

    public boolean canReceiveTransfers(UUID uuid) {
        BankAccount account = plugin.getBankManager().getAccount(uuid);
        return canReceiveTransfers(account);
    }

    private boolean canReceiveTransfers(BankAccount account) {
        return account != null
                && plugin.getConfigManager().isTransfersEnabled()
                && plugin.getConfigManager().hasUnlock(account.getLevel(), "TRANSFERS");
    }

    // ── Settings ─────────────────────────────────────────────────────────────

    public void openSettings(Player player) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        Inventory inv = Bukkit.createInventory(new BankGuiHolder(BankGuiHolder.Screen.SETTINGS), 27, TITLE_SETTINGS);
        fill(inv, glass());

        boolean autoUnlocked = plugin.getConfigManager().hasUnlock(account.getLevel(), "AUTO_DEPOSIT_TOGGLE");
        boolean autoAllowed = plugin.getConfigManager().isPlayerAutoDepositToggleAllowed();
        inv.setItem(11, makeItem(
                autoUnlocked && autoAllowed
                        ? (account.isAutoDepositEnabled() ? Material.LIME_DYE : Material.GRAY_DYE)
                        : Material.RED_STAINED_GLASS_PANE,
                "§aAuto-Deposit",
                autoUnlocked ? "§7Status: " + (account.isAutoDepositEnabled() ? "§aEnabled" : "§cDisabled")
                        : "§7Unlocks at level §5" + unlockLevelFor("AUTO_DEPOSIT_TOGGLE"),
                autoAllowed ? "§7Villager and pickup emeralds go to bank" : "§7Disabled by server config",
                "",
                autoUnlocked && autoAllowed ? "§eClick to toggle" : "§8Unavailable"
        ));

        boolean bankFundUnlocked = plugin.getConfigManager().hasUnlock(account.getLevel(), "BANK_FUNDED_TRADES");
        boolean bankFundAllowed = plugin.getConfigManager().isBankFundedTradesPlayerToggleAllowed();
        inv.setItem(15, makeItem(
                bankFundUnlocked && bankFundAllowed
                        ? (account.isBankFundedEnabled() ? Material.EMERALD : Material.GRAY_DYE)
                        : Material.RED_STAINED_GLASS_PANE,
                "§6Bank-Funded Trades",
                bankFundUnlocked ? "§7Status: " + (account.isBankFundedEnabled() ? "§aEnabled" : "§cDisabled")
                        : "§7Unlocks at level §5" + unlockLevelFor("BANK_FUNDED_TRADES"),
                bankFundAllowed ? "§7Bank covers missing villager trade emeralds" : "§7Disabled by server config",
                "",
                bankFundUnlocked && bankFundAllowed ? "§eClick to toggle" : "§8Unavailable"
        ));

        inv.setItem(22, makeBackHead("§7Back", "§7Return to main menu"));

        player.openInventory(inv);
    }

    // ── Chat input ────────────────────────────────────────────────────────────

    public void openSignInput(Player player, String action) {
        amountInputManager.openSignInput(player, action);
    }

    public void openChatInput(Player player, String action) {
        amountInputManager.openChatInput(player, action);
    }

    public String getPendingChat(UUID uuid) { return amountInputManager.getPendingChat(uuid); }
    public void clearPendingChat(UUID uuid) { amountInputManager.clearPendingChat(uuid); }
    public void clearPendingSign(UUID uuid) {
        amountInputManager.clearPendingSign(uuid);
    }

    public void clearPendingInputs() {
        amountInputManager.clearAll();
        amountKeypads.clear();
    }

    public void setAmountInputHandler(AmountInputManager.AmountInputHandler amountInputHandler) {
        amountInputManager.setAmountInputHandler(amountInputHandler);
    }

    // ── Savings account GUI ───────────────────────────────────────────────────

    public void openSavings(Player player) {
        plugin.getBankManager().processDueSavingsTransfers(player);
        BankAccount account = plugin.getBankManager().getAccount(player);
        LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());

        Inventory inv = Bukkit.createInventory(new BankGuiHolder(BankGuiHolder.Screen.SAVINGS), 36,
                savingsInventoryTitle(account));
        fill(inv, glass());

        long sCap = lvl != null ? lvl.getInterestAccountCap() : 0;
        List<PendingSavingsTransfer> pending = plugin.getBankManager().getPendingSavingsTransfers(player);
        long pendingDeposits = pendingAmount(pending, PendingSavingsTransfer.Type.DEPOSIT);
        long pendingWithdrawals = pendingAmount(pending, PendingSavingsTransfer.Type.WITHDRAW);
        long space = Math.max(0, sCap - account.getInterestBalance() - pendingDeposits);
        long bankCap = lvl != null ? lvl.getBankCap() : 0;
        long bankSpace = Math.max(0, bankCap - account.getBalance() - pendingWithdrawals);
        boolean interestActive = isInterestActive(account, lvl);
        int depositSlot = interestActive ? 10 : 11;
        int withdrawSlot = interestActive ? 12 : 13;
        int savingsSlot = interestActive ? 14 : 15;
        int interestSlot = 16;

        inv.setItem(depositSlot, makeTextureHead(
                DEPOSIT_HEAD,
                account.getBalance() > 0 && space > 0 ? "§aDeposit to Savings" : "§8Deposit to Savings",
                "§7Queue bank funds into savings",
                "§7Available space: §f" + fmt(space),
                "§7Queued: §6" + fmtCompact(pendingDeposits),
                "",
                account.getBalance() > 0 && space > 0 ? "§eClick to deposit" : "§8No space or balance"
        ));

        inv.setItem(savingsSlot, buildSavingsInfoItem(player, account, lvl, pending, sCap));

        inv.setItem(withdrawSlot, makeTextureHead(
                WITHDRAW_HEAD,
                account.getInterestBalance() > 0 && bankSpace > 0 ? "§cWithdraw from Savings" : "§8Withdraw from Savings",
                "§7Queue savings funds back to bank",
                "§7Available: §f" + fmt(Math.min(account.getInterestBalance(), bankSpace)),
                "§7Queued: §b" + fmtCompact(pendingWithdrawals),
                "",
                account.getInterestBalance() > 0 && bankSpace > 0 ? "§eClick to withdraw" : "§8Nothing to withdraw"
        ));

        if (interestActive) {
            inv.setItem(interestSlot, buildInterestInfoItem(account, lvl));
        }

        // Back — slot 31
        inv.setItem(31, makeBackHead("§7Back", "§7Return to main menu"));

        player.openInventory(inv);
    }

    public ItemStack buildSavingsInfoItem(Player player) {
        plugin.getBankManager().processDueSavingsTransfers(player);
        BankAccount account = plugin.getBankManager().getAccount(player);
        LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
        long sCap = lvl != null ? lvl.getInterestAccountCap() : 0;
        List<PendingSavingsTransfer> pending = plugin.getBankManager().getPendingSavingsTransfers(player);
        return buildSavingsInfoItem(player, account, lvl, pending, sCap);
    }

    private ItemStack buildSavingsInfoItem(Player player, BankAccount account, LevelConfig lvl,
                                           List<PendingSavingsTransfer> pending, long sCap) {
        List<String> infoLore = new ArrayList<>();
        long bankCap = lvl != null ? lvl.getBankCap() : 0;
        infoLore.add("§7Savings: §6" + fmt(account.getInterestBalance()) + " §8/ §8" + fmtCap(sCap));
        infoLore.add("§7Bank: §a" + fmt(account.getBalance()) + " §8/ §8" + fmtCap(bankCap));
        infoLore.add("§7Transfer delay: " + savingsDelayText());
        appendPendingTransfers(infoLore, pending);
        return applyInterestGlow(account, makeItem(Material.GOLD_INGOT,
                "§6Savings Account",
                infoLore.toArray(String[]::new)));
    }

    private ItemStack buildInterestInfoItem(BankAccount account, LevelConfig lvl) {
        long currentPayout = plugin.getInterestManager().getCurrentPayoutPreview(account);
        double onlinePercent = plugin.getInterestManager().getCurrentOnlinePercent(account);
        double requiredPercent = plugin.getConfigManager().getRequiredOnlinePercent();
        boolean eligible = plugin.getInterestManager().hasMetOnlineRequirement(account);
        return makeItem(Material.CLOCK, "§bInterest",
                "§8▸ §7Current payout: §a" + fmt(currentPayout),
                "§8▸ §7Online: §b" + (lvl != null ? lvl.getOnlineInterestRate() : 0) + "%",
                "§8▸ §7Offline: §9" + (lvl != null ? lvl.getOfflineInterestRate() : 0) + "%",
                "§8▸ §7Requirement: " + (eligible ? "§a" : "§c")
                        + formatPercent(onlinePercent) + "% §8/ §d" + formatPercent(requiredPercent) + "%",
                "§8▸ §7Next payout: §a" + formatTime(plugin.getInterestManager().getSecondsUntilNextPayout()));
    }

    private void updateSavingsCountdowns() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Inventory top = player.getOpenInventory().getTopInventory();
            if (!(top.getHolder() instanceof BankGuiHolder holder)
                    || holder.getScreen() != BankGuiHolder.Screen.SAVINGS) {
                continue;
            }

            boolean interestActive = isSavingsInterestActive(player);
            int savingsSlot = interestActive ? 14 : 15;
            top.setItem(4, glass());
            top.setItem(savingsSlot, buildSavingsInfoItem(player));
            if (interestActive) {
                BankAccount account = plugin.getBankManager().getAccount(player);
                LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
                top.setItem(16, buildInterestInfoItem(account, lvl));
            }
        }
    }

    public void openSavingsDepositAmount(Player player) {
        openSavingsAmountGUI(player, "SAVINGS_DEPOSIT");
    }

    public void openSavingsWithdrawAmount(Player player) {
        openSavingsAmountGUI(player, "SAVINGS_WITHDRAW");
    }

    private void openSavingsAmountGUI(Player player, String action) {
        plugin.getBankManager().processDueSavingsTransfers(player);
        boolean isDeposit = action.equals("SAVINGS_DEPOSIT");
        BankAccount account = plugin.getBankManager().getAccount(player);
        LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
        long total, half;
        if (isDeposit) {
            long sCap = lvl != null ? lvl.getInterestAccountCap() : 0;
            long pendingDeposits = plugin.getBankManager().getPendingSavingsAmount(
                    account.getPlayerUuid(), PendingSavingsTransfer.Type.DEPOSIT);
            total = Math.min(account.getBalance(), Math.max(0, sCap - account.getInterestBalance() - pendingDeposits));
        } else {
            long bankCap = lvl != null ? lvl.getBankCap() : 0;
            long pendingWithdrawals = plugin.getBankManager().getPendingSavingsAmount(
                    account.getPlayerUuid(), PendingSavingsTransfer.Type.WITHDRAW);
            long bankSpace = Math.max(0, bankCap - account.getBalance() - pendingWithdrawals);
            total = Math.min(account.getInterestBalance(), bankSpace);
        }
        half = total / 2;

        Inventory inv = Bukkit.createInventory(
                new BankGuiHolder(isDeposit ? BankGuiHolder.Screen.SAVINGS_DEPOSIT : BankGuiHolder.Screen.SAVINGS_WITHDRAW),
                27,
                isDeposit ? TITLE_SAVINGS_DEPOSIT : TITLE_SAVINGS_WITHDRAW
        );
        fill(inv, glass());

        inv.setItem(11, makeItem(Material.LIME_STAINED_GLASS_PANE, "§aAll",
                "§f" + fmt(total), "", "§eClick"));
        inv.setItem(13, makeItem(Material.YELLOW_STAINED_GLASS_PANE, "§eHalf",
                "§f" + fmt(half), "", "§eClick"));
        inv.setItem(15, makeItem(Material.PAPER, "§fCustom Amount",
                "§7Supports: §f1k§7, §f1.5k§7, §f1m", "", "§eClick"));

        inv.setItem(18, makeBackHead("§7Back", "§7Return to savings"));

        player.openInventory(inv);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String fmt(long amount) {
        return plugin.getConfigManager().formatAmount(amount);
    }

    private String fmtCompact(long amount) {
        return plugin.getConfigManager().formatCompactAmount(amount);
    }

    private String fmtCap(long amount) {
        return plugin.getConfigManager().formatCompactNumber(amount);
    }

    private String accountInventoryTitle(BankAccount account) {
        String balance = plugin.getConfigManager().formatCompactNumber(account.getBalance());
        return rightAlignedTitle(TITLE_ACCOUNT, balance, "§a§l");
    }

    private String savingsInventoryTitle(BankAccount account) {
        String balance = plugin.getConfigManager().formatCompactNumber(account.getInterestBalance());
        return rightAlignedTitle(TITLE_SAVINGS, balance, "§6§l");
    }

    private String rightAlignedTitle(String label, String value, String valueColor) {
        // Push the value so its right edge sits flush against the right inner edge of a
        // 9-wide chest GUI (~160px of title space from the left text origin). A space is 4px;
        // no upper clamp, otherwise short values can't reach the edge and leave a big gap.
        int targetPixels = 160;
        int usedPixels = minecraftTextWidth(label, false) + minecraftTextWidth(value, true);
        int spaces = Math.max(1, (targetPixels - usedPixels) / 4);
        return label + " ".repeat(spaces) + valueColor + value + "§r";
    }

    private int minecraftTextWidth(String text, boolean boldDefault) {
        int width = 0;
        boolean bold = boldDefault;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(++i));
                if (code == 'l') bold = true;
                else if (code == 'r' || "0123456789abcdef".indexOf(code) >= 0) bold = boldDefault;
                continue;
            }
            int charWidth = minecraftCharWidth(c);
            width += charWidth;
            if (bold && c != ' ') width += 1;
        }
        return width;
    }

    private int minecraftCharWidth(char c) {
        return switch (c) {
            case ' ', '.' -> 4;
            case 'i', 'l', '!', ':', ';', '|', '\'' -> 2;
            case ',', '`' -> 3;
            case 'I', '[', ']', 't' -> 4;
            case 'f', 'k', '(', ')', '{', '}' -> 5;
            default -> 6;
        };
    }

    private String savingsDelayText() {
        long seconds = plugin.getConfigManager().getInterestAccountDelaySeconds();
        return seconds <= 0 ? "§aDisabled" : "§f" + formatTime(seconds);
    }

    public boolean isSavingsInterestActive(Player player) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
        return isInterestActive(account, lvl);
    }

    private boolean isInterestActive(BankAccount account, LevelConfig lvl) {
        return account != null
                && lvl != null
                && plugin.getConfigManager().isInterestEnabled()
                && plugin.getConfigManager().hasUnlock(account.getLevel(), "INTEREST")
                && (lvl.getOnlineInterestRate() > 0 || lvl.getOfflineInterestRate() > 0);
    }

    private String formatWhole(double value) {
        return String.valueOf((long) Math.floor(value));
    }

    private String formatPercent(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.valueOf((long) Math.rint(value));
        }
        return String.format(Locale.US, "%.1f", value);
    }

    private long countCurrency(Player player) {
        return ItemCounter.countInInventory(player, plugin.getConfigManager().getCurrencyMaterial(),
                plugin, plugin.getConfigManager().isBankVerifiedCurrencyEnabled());
    }

    public int levelAtSlot(int slot) {
        List<Integer> levels = new ArrayList<>(plugin.getConfigManager().getAllLevels().keySet());
        Collections.sort(levels);
        int rows = Math.max(4, Math.min(6, (int) Math.ceil(levels.size() / 7.0) + 1));
        List<Integer> slots = centeredContentSlots(rows, levels.size());
        int index = slots.indexOf(slot);
        return index >= 0 && index < levels.size() ? levels.get(index) : -1;
    }

    private List<Integer> centeredContentSlots(int rows, int count) {
        List<Integer> slots = new ArrayList<>();
        int usableRows = Math.max(1, rows - 1);
        int remaining = count;
        int levelIndex = 0;
        int startRow = count <= 7 && usableRows > 1 ? usableRows / 2 : 0;
        for (int row = startRow; row < usableRows && remaining > 0; row++) {
            int itemsThisRow = Math.min(7, remaining);
            int startCol = 1 + ((7 - itemsThisRow) / 2);
            for (int col = startCol; col < startCol + itemsThisRow; col++) {
                slots.add(row * 9 + col);
                levelIndex++;
            }
            remaining = count - levelIndex;
        }
        return slots;
    }

    private boolean canAffordLevel(Player player, LevelConfig cfg) {
        if (cfg == null) return false;
        BankAccount account = plugin.getBankManager().getAccount(player);
        long hand = countCurrency(player);
        long total = account.getBalance() + hand;
        if (total < cfg.getUpgradeCostEmeralds()) return false;
        for (Map.Entry<Material, Integer> entry : cfg.getUpgradeCostItems().entrySet()) {
            if (ItemCounter.countInInventory(player, entry.getKey()) < entry.getValue()) return false;
        }
        for (Map.Entry<String, Double> requirement : cfg.getPlaceholderRequirements().entrySet()) {
            if (!hasPlaceholderRequirement(player, requirement.getKey(), requirement.getValue())) return false;
        }
        return true;
    }

    private boolean hasPlaceholderRequirement(Player player, String placeholder, double requiredValue) {
        if (plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) return false;
        String value = me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player, placeholder).trim();
        try {
            return Double.parseDouble(value) >= requiredValue;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private List<Integer> borderedContentSlots(int rows) {
        List<Integer> slots = new ArrayList<>();
        for (int row = 1; row < rows - 1; row++) {
            for (int col = 1; col <= 7; col++) {
                slots.add(row * 9 + col);
            }
        }
        return slots;
    }

    private List<Integer> transferContentSlots(int rows) {
        List<Integer> slots = new ArrayList<>();
        for (int row = 0; row < rows - 1; row++) {
            for (int col = 0; col < 9; col++) {
                slots.add(row * 9 + col);
            }
        }
        return slots;
    }

    private int transferRowsForTargetCount(int targetCount) {
        int contentRows = Math.max(1, (int) Math.ceil(Math.max(1, targetCount) / 9.0));
        return Math.max(2, Math.min(6, contentRows + 1));
    }

    private Set<Transaction.Type> transactionTypes(BankGuiHolder.HistoryFilter filter) {
        return switch (filter) {
            case ALL -> Collections.emptySet();
            case SAVINGS -> EnumSet.of(Transaction.Type.INTEREST_ACCOUNT_DEPOSIT, Transaction.Type.INTEREST_ACCOUNT_WITHDRAW);
            case VILLAGER_TRADES -> EnumSet.of(Transaction.Type.BANK_FUNDED_TRADE);
            case TRANSFERS -> EnumSet.of(Transaction.Type.TRANSFER_IN, Transaction.Type.TRANSFER_OUT);
        };
    }

    private String[] filterLore(BankGuiHolder.HistoryFilter current) {
        List<String> lore = new ArrayList<>();
        for (BankGuiHolder.HistoryFilter filter : BankGuiHolder.HistoryFilter.values()) {
            lore.add(filter == current
                    ? "§6> " + filter.label()
                    : "§8  " + filter.label());
        }
        lore.add("");
        lore.add("§eClick to switch");
        return lore.toArray(String[]::new);
    }

    private long pendingAmount(List<PendingSavingsTransfer> transfers, PendingSavingsTransfer.Type type) {
        long total = 0;
        for (PendingSavingsTransfer transfer : transfers) {
            if (transfer.getType() == type) total += transfer.getAmount();
        }
        return total;
    }

    private List<BankAccount> transferTargets(Player player) {
        List<BankAccount> accounts = new ArrayList<>(plugin.getDatabase().getTopBalances(Integer.MAX_VALUE));
        accounts.removeIf(account -> account.getPlayerUuid().equals(player.getUniqueId()));
        accounts.sort(Comparator.comparing(account -> {
            OfflinePlayer offline = plugin.getServer().getOfflinePlayer(account.getPlayerUuid());
            return offline.getName() != null ? offline.getName().toLowerCase(Locale.ROOT) : account.getPlayerUuid().toString();
        }));
        return accounts;
    }

    private void appendPendingTransfers(List<String> lore, List<PendingSavingsTransfer> transfers) {
        if (transfers.isEmpty()) {
            return;
        }

        long now = System.currentTimeMillis() / 1000;
        lore.add("");
        lore.add("§8Pending transfers:");
        int shown = 0;
        for (PendingSavingsTransfer transfer : transfers) {
            if (shown >= 5) break;
            boolean deposit = transfer.getType() == PendingSavingsTransfer.Type.DEPOSIT;
            String arrow = deposit ? "§a→" : "§c←";
            String amount = (deposit ? "§a" : "§c") + fmtCompact(transfer.getAmount());
            lore.add(arrow + " " + amount + " §8| §7" + formatTime(transfer.getUnlockTime() - now));
            shown++;
        }
        if (transfers.size() > shown) {
            lore.add("§8+" + (transfers.size() - shown) + " more");
        }
    }

    private PendingSavingsTransfer findPendingSavingsTransfer(Transaction transaction, List<PendingSavingsTransfer> pendingTransfers) {
        PendingSavingsTransfer.Type pendingType = switch (transaction.getType()) {
            case INTEREST_ACCOUNT_DEPOSIT -> PendingSavingsTransfer.Type.DEPOSIT;
            case INTEREST_ACCOUNT_WITHDRAW -> PendingSavingsTransfer.Type.WITHDRAW;
            default -> null;
        };
        if (pendingType == null) return null;

        for (PendingSavingsTransfer transfer : pendingTransfers) {
            if (transfer.getType() == pendingType
                    && Math.abs(transfer.getCreatedAt() - transaction.getTimestamp()) <= 2) {
                return transfer;
            }
        }
        return null;
    }

    public int unlockLevelFor(String feature) {
        for (Map.Entry<Integer, LevelConfig> e : plugin.getConfigManager().getAllLevels().entrySet()) {
            if (e.getValue().hasUnlock(feature)) return e.getKey();
        }
        return -1;
    }

    private void fill(Inventory inv, ItemStack item) {
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, item);
    }

    private ItemStack glass() {
        return makeItem(Material.GRAY_STAINED_GLASS_PANE, " ");
    }

    public static ItemStack makeItem(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        if (lore.length > 0) meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack applyInterestGlow(BankAccount account, ItemStack item) {
        LevelConfig lvl = plugin.getConfigManager().getLevelConfig(account.getLevel());
        if (!isInterestActive(account, lvl)) return item;

        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack makePlayerHead(OfflinePlayer owner, String name, String... lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(owner);
        meta.setDisplayName(name);
        if (lore.length > 0) meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack makeDigitHead(int digit, String name, String... lore) {
        if (digit < 0 || digit > 9) return makeItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        return makeTextureHead(DIGIT_HEADS[digit], name, lore);
    }

    private ItemStack makeNextHead(String name, String... lore) {
        return makeTextureHead(NEXT_HEAD, name, lore);
    }

    private ItemStack makePreviousHead(String name, String... lore) {
        return makeTextureHead(PREVIOUS_HEAD, name, lore);
    }

    private ItemStack makeBackHead(String name, String... lore) {
        return makeTextureHead(BACK_HEAD, name, lore);
    }

    private ItemStack makeTextureHead(String texture, String name, String... lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setDisplayName(name);
        if (lore.length > 0) meta.setLore(Arrays.asList(lore));

        try {
            String json = new String(Base64.getDecoder().decode(texture), StandardCharsets.UTF_8);
            String marker = "\"url\":\"";
            int start = json.indexOf(marker);
            if (start >= 0) {
                start += marker.length();
                int end = json.indexOf('"', start);
                if (end > start) {
                    PlayerProfile profile = Bukkit.createPlayerProfile(UUID.randomUUID());
                    PlayerTextures textures = profile.getTextures();
                    textures.setSkin(new URL(json.substring(start, end)));
                    profile.setTextures(textures);
                    meta.setOwnerProfile(profile);
                }
            }
        } catch (Exception ignored) {
        }

        item.setItemMeta(meta);
        return item;
    }

    public static String formatTime(long seconds) {
        if (seconds <= 0) return "0 s";
        long d = seconds / 86400;
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        if (d > 0) return d + " d";
        if (h > 0) return h + " h";
        if (m > 0) return m + " m";
        return s + " s";
    }

    private String formatMaterial(Material mat) {
        return mat.name().replace("_", " ").toLowerCase();
    }

    private List<String> displayUnlocks(List<String> unlocks) {
        List<String> display = new ArrayList<>();
        boolean combinedDepositWithdraw = unlocks.contains("DEPOSIT") && unlocks.contains("WITHDRAW");
        for (String unlock : unlocks) {
            if (combinedDepositWithdraw && unlock.equals("WITHDRAW")) continue;
            display.add(unlock);
        }
        return display;
    }

    private String formatUnlock(String unlock) {
        return switch (unlock) {
            case "DEPOSIT"              -> "Deposit & Withdraw";
            case "INTEREST"             -> "Interest earnings";
            case "TRANSFERS"            -> "Player transfers";
            case "TRANSACTION_HISTORY"  -> "Transaction history";
            case "AUTO_DEPOSIT_TOGGLE"  -> "Auto-deposit toggle";
            case "INTEREST_ACCOUNT"     -> "Savings account";
            default -> unlock.replace("_", " ").toLowerCase();
        };
    }

    private String formatType(Transaction.Type type) {
        return switch (type) {
            case DEPOSIT                  -> "Deposit";
            case WITHDRAW                 -> "Withdraw";
            case TRANSFER_OUT             -> "Transfer Out";
            case TRANSFER_IN              -> "Transfer In";
            case INTEREST                 -> "Interest Payout";
            case INTEREST_ACCOUNT_DEPOSIT -> "Savings Deposit";
            case INTEREST_ACCOUNT_WITHDRAW-> "Savings Withdraw";
            case ADMIN_ADD                -> "Admin Add";
            case ADMIN_REMOVE             -> "Admin Remove";
            case ADMIN_SET                -> "Admin Set";
            case BANK_FUNDED_TRADE        -> "Bank-Funded Trade";
        };
    }

    private String colorForTransaction(Transaction.Type type) {
        return switch (type) {
            case DEPOSIT, TRANSFER_IN, INTEREST, ADMIN_ADD                            -> "§a";
            case WITHDRAW, TRANSFER_OUT, BANK_FUNDED_TRADE, ADMIN_REMOVE              -> "§c";
            case INTEREST_ACCOUNT_DEPOSIT                                             -> "§6";
            case INTEREST_ACCOUNT_WITHDRAW                                            -> "§c";
            case ADMIN_SET                                                            -> "§e";
        };
    }

    private Material materialForTransaction(Transaction.Type type) {
        return switch (type) {
            case DEPOSIT                                        -> Material.LIME_STAINED_GLASS_PANE;
            case WITHDRAW                                       -> Material.RED_STAINED_GLASS_PANE;
            case INTEREST_ACCOUNT_DEPOSIT                       -> Material.GOLD_INGOT;
            case INTEREST_ACCOUNT_WITHDRAW                      -> Material.GOLD_NUGGET;
            case TRANSFER_OUT                                    -> Material.ORANGE_STAINED_GLASS_PANE;
            case TRANSFER_IN                                     -> Material.CYAN_STAINED_GLASS_PANE;
            case INTEREST                                        -> Material.SUNFLOWER;
            case BANK_FUNDED_TRADE                               -> Material.EMERALD;
            default                                              -> Material.PAPER;
        };
    }

    private record AmountKeypadSession(String action, long amount) {}
}
