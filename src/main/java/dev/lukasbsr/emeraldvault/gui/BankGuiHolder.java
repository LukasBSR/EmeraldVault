package dev.lukasbsr.emeraldvault.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class BankGuiHolder implements InventoryHolder {

    public enum HistoryFilter {
        ALL("All"),
        SAVINGS("Savings transfers"),
        VILLAGER_TRADES("Villager trades"),
        TRANSFERS("Transfers");

        private final String label;

        HistoryFilter(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public HistoryFilter next() {
            HistoryFilter[] values = values();
            return values[(ordinal() + 1) % values.length];
        }
    }

    public enum Screen {
        MAIN,
        ACCOUNT,
        DEPOSIT,
        WITHDRAW,
        LEVELS,
        HISTORY,
        SETTINGS,
        TRANSFER,
        AMOUNT_INPUT,
        SAVINGS,
        SAVINGS_DEPOSIT,
        SAVINGS_WITHDRAW
    }

    private final Screen screen;
    private final int page;
    private final HistoryFilter historyFilter;

    public BankGuiHolder(Screen screen) {
        this(screen, 0, HistoryFilter.ALL);
    }

    public BankGuiHolder(Screen screen, int page) {
        this(screen, page, HistoryFilter.ALL);
    }

    public BankGuiHolder(Screen screen, int page, HistoryFilter historyFilter) {
        this.screen = screen;
        this.page = page;
        this.historyFilter = historyFilter;
    }

    public Screen getScreen() {
        return screen;
    }

    public int getPage() {
        return page;
    }

    public HistoryFilter getHistoryFilter() {
        return historyFilter;
    }

    @Override
    public Inventory getInventory() {
        return null;
    }
}
