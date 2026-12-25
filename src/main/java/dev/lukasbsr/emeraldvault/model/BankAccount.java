package dev.lukasbsr.emeraldvault.model;

import java.util.UUID;

public class BankAccount {

    private final UUID playerUuid;
    private long balance;
    private long interestBalance;
    private int level;
    private long lastInterestPayout;      // epoch seconds
    private long interestLastTracked;     // epoch seconds
    private long interestOnlineSeconds;
    private long interestOfflineSeconds;
    private double interestAccrued;
    private boolean interestTrackingOnline;
    private boolean autoDepositEnabled;
    private boolean bankFundedEnabled;

    public BankAccount(UUID playerUuid, long balance, long interestBalance, int level,
                       long lastInterestPayout, boolean autoDepositEnabled, boolean bankFundedEnabled) {
        this(playerUuid, balance, interestBalance, level, lastInterestPayout, 0, 0, 0, 0.0, false,
                autoDepositEnabled, bankFundedEnabled);
    }

    public BankAccount(UUID playerUuid, long balance, long interestBalance, int level,
                       long lastInterestPayout, long interestLastTracked,
                       long interestOnlineSeconds, long interestOfflineSeconds,
                       double interestAccrued, boolean interestTrackingOnline,
                       boolean autoDepositEnabled, boolean bankFundedEnabled) {
        this.playerUuid = playerUuid;
        this.balance = balance;
        this.interestBalance = interestBalance;
        this.level = level;
        this.lastInterestPayout = lastInterestPayout;
        this.interestLastTracked = interestLastTracked;
        this.interestOnlineSeconds = interestOnlineSeconds;
        this.interestOfflineSeconds = interestOfflineSeconds;
        this.interestAccrued = interestAccrued;
        this.interestTrackingOnline = interestTrackingOnline;
        this.autoDepositEnabled = autoDepositEnabled;
        this.bankFundedEnabled = bankFundedEnabled;
    }

    public UUID getPlayerUuid() { return playerUuid; }

    public long getBalance() { return balance; }
    public void setBalance(long balance) { this.balance = balance; }

    public long getInterestBalance() { return interestBalance; }
    public void setInterestBalance(long interestBalance) { this.interestBalance = interestBalance; }

    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = level; }

    public long getLastInterestPayout() { return lastInterestPayout; }
    public void setLastInterestPayout(long lastInterestPayout) { this.lastInterestPayout = lastInterestPayout; }

    public long getInterestLastTracked() { return interestLastTracked; }
    public void setInterestLastTracked(long interestLastTracked) { this.interestLastTracked = interestLastTracked; }

    public long getInterestOnlineSeconds() { return interestOnlineSeconds; }
    public void setInterestOnlineSeconds(long interestOnlineSeconds) { this.interestOnlineSeconds = interestOnlineSeconds; }

    public long getInterestOfflineSeconds() { return interestOfflineSeconds; }
    public void setInterestOfflineSeconds(long interestOfflineSeconds) { this.interestOfflineSeconds = interestOfflineSeconds; }

    public double getInterestAccrued() { return interestAccrued; }
    public void setInterestAccrued(double interestAccrued) { this.interestAccrued = interestAccrued; }

    public boolean isInterestTrackingOnline() { return interestTrackingOnline; }
    public void setInterestTrackingOnline(boolean interestTrackingOnline) { this.interestTrackingOnline = interestTrackingOnline; }

    public boolean isAutoDepositEnabled() { return autoDepositEnabled; }
    public void setAutoDepositEnabled(boolean autoDepositEnabled) { this.autoDepositEnabled = autoDepositEnabled; }

    public boolean isBankFundedEnabled() { return bankFundedEnabled; }
    public void setBankFundedEnabled(boolean bankFundedEnabled) { this.bankFundedEnabled = bankFundedEnabled; }
}
