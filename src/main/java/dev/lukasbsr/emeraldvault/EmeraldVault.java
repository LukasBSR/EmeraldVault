package dev.lukasbsr.emeraldvault;

import dev.lukasbsr.emeraldvault.commands.*;
import dev.lukasbsr.emeraldvault.config.ConfigManager;
import dev.lukasbsr.emeraldvault.storage.Database;
import dev.lukasbsr.emeraldvault.storage.SQLiteDatabase;
import dev.lukasbsr.emeraldvault.gui.GUIManager;
import dev.lukasbsr.emeraldvault.hook.VaultHook;
import dev.lukasbsr.emeraldvault.listener.AutoDepositListener;
import dev.lukasbsr.emeraldvault.listener.BankFundedTradesListener;
import dev.lukasbsr.emeraldvault.listener.ChatInputListener;
import dev.lukasbsr.emeraldvault.listener.GUIListener;
import dev.lukasbsr.emeraldvault.listener.PlayerListener;
import dev.lukasbsr.emeraldvault.bank.BankManager;
import dev.lukasbsr.emeraldvault.interest.InterestManager;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public class EmeraldVault extends JavaPlugin {

    private static EmeraldVault instance;
    private ConfigManager configManager;
    private Database database;
    private BankManager bankManager;
    private InterestManager interestManager;
    private VaultHook vaultHook;
    private GUIManager guiManager;
    private AutoDepositListener autoDepositListener;
    private BankFundedTradesListener bankFundedTradesListener;

    @Override
    public void onEnable() {
        instance = this;

        saveDefaultConfig();
        configManager = new ConfigManager(this);

        database = new SQLiteDatabase(this);
        database.initialize();

        bankManager = new BankManager(this);
        interestManager = new InterestManager(this);

        guiManager = new GUIManager(this);

        vaultHook = new VaultHook(this);
        vaultHook.setup();

        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new dev.lukasbsr.emeraldvault.hook.PlaceholderHook(this).register();
            getLogger().info("PlaceholderAPI hooked.");
        }

        registerCommands();
        registerListeners();

        interestManager.startTask();

        printStartupBanner();
        printConfigWarningSummary();
    }

    @Override
    public void onDisable() {
        if (autoDepositListener != null) autoDepositListener.flushPickupDeposits();
        if (bankFundedTradesListener != null) bankFundedTradesListener.cleanupAll();
        if (guiManager != null) guiManager.clearPendingInputs();
        if (interestManager != null) interestManager.processServerShutdown();
        if (interestManager != null) interestManager.stopTask();
        if (vaultHook != null) vaultHook.shutdown();
        if (database != null) database.close();
        getLogger().info("EmeraldVault disabled.");
    }

    public void reloadRuntime() {
        if (autoDepositListener != null) autoDepositListener.flushPickupDeposits();
        if (bankFundedTradesListener != null) bankFundedTradesListener.cleanupAll();
        if (interestManager != null) {
            interestManager.processAllAccountsNow();
            interestManager.stopTask();
        }
        if (guiManager != null) guiManager.clearPendingInputs();

        configManager.reload();

        if (interestManager != null) interestManager.startTask();
        if (guiManager != null) guiManager.refreshOpenBankGuis();
    }

    private void registerCommands() {
        getCommand("balance").setExecutor(new BalanceCommand(this));
        BankCommand bankCommand = new BankCommand(this);
        getCommand("bank").setExecutor(bankCommand);
        getCommand("bank").setTabCompleter(bankCommand);
        EmeraldVaultCommand adminCommand = new EmeraldVaultCommand(this);
        getCommand("emeraldvault").setExecutor(adminCommand);
        getCommand("emeraldvault").setTabCompleter(adminCommand);
        getCommand("deposit").setExecutor(new DepositCommand(this));
        getCommand("withdraw").setExecutor(new WithdrawCommand(this));
        TransferCommand transferCommand = new TransferCommand(this);
        getCommand("pay").setExecutor(transferCommand);
        getCommand("pay").setTabCompleter(transferCommand);
        getCommand("interest").setExecutor(new InterestCommand(this));
        getCommand("baltop").setExecutor(new BaltopCommand(this));
    }

    private void registerListeners() {
        autoDepositListener = new AutoDepositListener(this);
        getServer().getPluginManager().registerEvents(autoDepositListener, this);
        bankFundedTradesListener = new BankFundedTradesListener(this);
        getServer().getPluginManager().registerEvents(bankFundedTradesListener, this);
        getServer().getPluginManager().registerEvents(new GUIListener(this), this);
        getServer().getPluginManager().registerEvents(new ChatInputListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
    }

    public static EmeraldVault getInstance() { return instance; }
    public ConfigManager getConfigManager() { return configManager; }
    public Database getDatabase() { return database; }
    public BankManager getBankManager() { return bankManager; }
    public InterestManager getInterestManager() { return interestManager; }
    public VaultHook getVaultHook() { return vaultHook; }
    public GUIManager getGUIManager() { return guiManager; }

    private void printStartupBanner() {
        ConsoleCommandSender console = getServer().getConsoleSender();
        String version = getDescription().getVersion().replaceFirst("(?i)-SNAPSHOT$", "");
        console.sendMessage("§8┌──────────────────────────────────────┐");
        console.sendMessage(centerBannerLine("§a███████╗███╗   ███╗§6██╗   ██╗"));
        console.sendMessage(centerBannerLine("§a██╔════╝████╗ ████║§6██║   ██║"));
        console.sendMessage(centerBannerLine("§a█████╗  ██╔████╔██║§6██║   ██║"));
        console.sendMessage(centerBannerLine("§a██╔══╝  ██║╚██╔╝██║§6╚██╗ ██╔╝"));
        console.sendMessage(centerBannerLine("§a███████╗██║ ╚═╝ ██║§6 ╚████╔╝"));
        console.sendMessage(centerBannerLine("§a╚══════╝╚═╝     ╚═╝§6  ╚═══╝"));
        console.sendMessage(centerBannerLine("§a§lEmerald§6§lVault"));
        console.sendMessage(centerBannerLine("§7v§f" + version + " §8| §7by §fLukasBSR §8\\ §fCansix"));
        console.sendMessage("§8└──────────────────────────────────────┘");
    }

    private void printConfigWarningSummary() {
        if (configManager == null || !configManager.hasValidationWarnings()) return;

        ConsoleCommandSender console = getServer().getConsoleSender();
        int count = configManager.getValidationWarnings().size();
        console.sendMessage("§c[EmeraldVault] Config loaded with §e" + count + " §cwarning"
                + (count == 1 ? "" : "s") + "§c. Check the console lines above for details.");
    }

    private String centerBannerLine(String content) {
        int width = 38;
        int visible = visibleLength(content);
        int padding = Math.max(0, width - visible);
        int left = padding / 2;
        int right = padding - left;
        return "§8│" + " ".repeat(left) + content + " ".repeat(right) + "§8│";
    }

    private int visibleLength(String text) {
        int length = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '§' && i + 1 < text.length()) {
                i++;
                continue;
            }
            length++;
        }
        return length;
    }
}
