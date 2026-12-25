package dev.lukasbsr.emeraldvault.interest;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import dev.lukasbsr.emeraldvault.model.BankAccount;
import dev.lukasbsr.emeraldvault.model.LevelConfig;
import dev.lukasbsr.emeraldvault.model.Transaction;
import dev.lukasbsr.emeraldvault.util.Sounds;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;

public class InterestManager {

    private static final long CHECK_INTERVAL_TICKS = 20L;

    private final EmeraldVault plugin;
    private BukkitTask task;
    private long lastPayoutCheck;

    public InterestManager(EmeraldVault plugin) {
        this.plugin = plugin;
    }

    public void startTask() {
        stopTask();
        if (!plugin.getConfigManager().isInterestEnabled()) return;

        processServerStart();
        lastPayoutCheck = now();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::processScheduledInterestCheck, CHECK_INTERVAL_TICKS, CHECK_INTERVAL_TICKS);
    }

    public void stopTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public void processServerShutdown() {
        long now = now();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            BankAccount account = plugin.getBankManager().getAccount(player);
            settleUntil(account, plugin.getConfigManager().isWorldAllowed(player), now);
            account.setInterestTrackingOnline(false);
            account.setInterestLastTracked(now);
            plugin.getBankManager().saveAccount(account);
        }
    }

    public void processAllAccountsNow() {
        processInterest();
    }

    private void processScheduledInterestCheck() {
        if (!plugin.getConfigManager().isInterestEnabled()) return;

        long current = now();
        long next = nextPayoutAfter(lastPayoutCheck);
        if (next <= current) {
            processInterest();
        }
        lastPayoutCheck = current;
    }

    public void markOnline(Player player) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        plugin.getBankManager().processDueSavingsTransfers(account);
        long now = now();
        settleUntil(account, false, now);
        account.setInterestTrackingOnline(true);
        account.setInterestLastTracked(now);
        plugin.getBankManager().saveAccount(account);
    }

    public void markOffline(Player player) {
        BankAccount account = plugin.getBankManager().getAccount(player);
        plugin.getBankManager().processDueSavingsTransfers(account);
        long now = now();
        settleUntil(account, true, now);
        account.setInterestTrackingOnline(false);
        account.setInterestLastTracked(now);
        plugin.getBankManager().saveAccount(account);
    }

    public void settleAccount(BankAccount account) {
        if (account == null) return;
        Player player = plugin.getServer().getPlayer(account.getPlayerUuid());
        boolean online = player != null && plugin.getConfigManager().isWorldAllowed(player);
        settleUntil(account, online, now());
        account.setInterestTrackingOnline(online);
        plugin.getBankManager().saveAccount(account);
    }

    public void settleUntil(BankAccount account, boolean onlineSegment, long targetTime) {
        if (account == null || targetTime <= 0) return;

        if (account.getLastInterestPayout() <= 0 || account.getInterestLastTracked() <= 0) {
            account.setLastInterestPayout(previousPayout(targetTime));
            account.setInterestLastTracked(targetTime);
            account.setInterestOnlineSeconds(0);
            account.setInterestOfflineSeconds(0);
            account.setInterestAccrued(0);
            return;
        }

        long cursor = account.getInterestLastTracked();
        if (targetTime <= cursor) return;

        while (cursor < targetTime) {
            long nextPayout = nextPayoutAfter(account.getLastInterestPayout());
            if (nextPayout <= cursor) {
                completePayout(account, nextPayout);
                cursor = account.getInterestLastTracked();
                continue;
            }

            long segmentEnd = Math.min(targetTime, nextPayout);
            accrueSegment(account, onlineSegment, cursor, segmentEnd);
            cursor = segmentEnd;
            account.setInterestLastTracked(cursor);

            if (cursor == nextPayout) {
                completePayout(account, nextPayout);
                cursor = account.getInterestLastTracked();
            }
        }
    }

    private void processServerStart() {
        long now = now();
        for (BankAccount snapshot : plugin.getDatabase().getTopBalances(Integer.MAX_VALUE)) {
            Player onlinePlayer = plugin.getServer().getPlayer(snapshot.getPlayerUuid());
            BankAccount account = resolveAccount(snapshot.getPlayerUuid(), onlinePlayer, snapshot);
            plugin.getBankManager().processDueSavingsTransfers(account);
            settleUntil(account, false, now);
            account.setInterestTrackingOnline(onlinePlayer != null && plugin.getConfigManager().isWorldAllowed(onlinePlayer));
            account.setInterestLastTracked(now);
            plugin.getBankManager().saveAccount(account);
        }
    }

    private void processInterest() {
        if (!plugin.getConfigManager().isInterestEnabled()) return;

        long now = now();
        List<BankAccount> snapshots = plugin.getDatabase().getTopBalances(Integer.MAX_VALUE);
        for (BankAccount snapshot : snapshots) {
            Player onlinePlayer = plugin.getServer().getPlayer(snapshot.getPlayerUuid());
            BankAccount account = resolveAccount(snapshot.getPlayerUuid(), onlinePlayer, snapshot);

            plugin.getBankManager().processDueSavingsTransfers(account);
            boolean online = onlinePlayer != null && plugin.getConfigManager().isWorldAllowed(onlinePlayer);
            settleUntil(account, online, now);
            account.setInterestTrackingOnline(online);
            plugin.getBankManager().saveAccount(account);
        }
    }

    /**
     * Picks the authoritative account object for a background pass. A loaded (cached) account
     * always wins over the DB snapshot so we never settle a stale copy and later overwrite the
     * row — which previously could double-pay interest or roll a balance back.
     */
    private BankAccount resolveAccount(UUID uuid, Player onlinePlayer, BankAccount snapshot) {
        if (onlinePlayer != null) return plugin.getBankManager().getAccount(onlinePlayer);
        BankAccount cached = plugin.getBankManager().getCachedAccount(uuid);
        return cached != null ? cached : snapshot;
    }

    private void accrueSegment(BankAccount account, boolean onlineSegment, long start, long end) {
        long duration = end - start;
        if (duration <= 0) return;

        // Store minute-rounded durations in the existing seconds fields to avoid noisy sub-minute accrual.
        long durationMinutes = duration / 60;
        if (durationMinutes <= 0) return;

        if (onlineSegment) {
            account.setInterestOnlineSeconds(safeAdd(account.getInterestOnlineSeconds(), durationMinutes * 60));
        } else {
            account.setInterestOfflineSeconds(safeAdd(account.getInterestOfflineSeconds(), durationMinutes * 60));
        }

        if (!plugin.getConfigManager().isInterestEnabled()
                || !plugin.getConfigManager().isInterestAccountEnabled()
                || !plugin.getConfigManager().hasUnlock(account.getLevel(), "INTEREST")
                || !plugin.getConfigManager().hasUnlock(account.getLevel(), "INTEREST_ACCOUNT")
                || account.getInterestBalance() <= 0) {
            return;
        }

        LevelConfig levelConfig = plugin.getConfigManager().getLevelConfig(account.getLevel());
        if (levelConfig == null) return;

        long windowMinutes = Math.max(1, (nextPayoutAfter(account.getLastInterestPayout()) - account.getLastInterestPayout()) / 60);
        double rate = onlineSegment ? levelConfig.getOnlineInterestRate() : levelConfig.getOfflineInterestRate();
        if (rate <= 0) return;

        double accrued = account.getInterestBalance() * (durationMinutes / (double) windowMinutes) * (rate / 100.0);
        account.setInterestAccrued(account.getInterestAccrued() + accrued);
    }

    private void completePayout(BankAccount account, long payoutTime) {
        long windowMinutes = Math.max(1, (payoutTime - account.getLastInterestPayout()) / 60);
        long onlineMinutes = account.getInterestOnlineSeconds() / 60;
        double requiredPercent = plugin.getConfigManager().getRequiredOnlinePercent();
        double onlinePercent = (onlineMinutes * 100.0) / windowMinutes;

        if (requiredPercent <= 0 || onlinePercent >= requiredPercent) {
            payInterest(account, payoutTime);
        }

        account.setLastInterestPayout(payoutTime);
        account.setInterestLastTracked(payoutTime);
        account.setInterestOnlineSeconds(0);
        account.setInterestOfflineSeconds(0);
        account.setInterestAccrued(0);
    }

    private void payInterest(BankAccount account, long payoutTime) {
        if (!plugin.getConfigManager().isInterestEnabled()
                || !plugin.getConfigManager().isInterestAccountEnabled()
                || !plugin.getConfigManager().hasUnlock(account.getLevel(), "INTEREST")
                || !plugin.getConfigManager().hasUnlock(account.getLevel(), "INTEREST_ACCOUNT")) {
            return;
        }

        LevelConfig levelConfig = plugin.getConfigManager().getLevelConfig(account.getLevel());
        if (levelConfig == null) return;

        long earned = (long) Math.floor(account.getInterestAccrued());
        long maxPayout = plugin.getConfigManager().getMaxInterestPayout();
        if (maxPayout > 0) earned = Math.min(earned, maxPayout);
        if (earned <= 0) return;

        long savingsSpace = Math.max(0, levelConfig.getInterestAccountCap() - account.getInterestBalance());
        long paidToSavings = Math.min(earned, savingsSpace);
        if (paidToSavings > 0) {
            account.setInterestBalance(account.getInterestBalance() + paidToSavings);
        }

        long paidToBank = 0;
        long remaining = earned - paidToSavings;
        if (remaining > 0 && "PAY_TO_BANK".equals(plugin.getConfigManager().getInterestOverflowMode())) {
            long bankSpace = Math.max(0, levelConfig.getBankCap() - account.getBalance());
            paidToBank = Math.min(remaining, bankSpace);
            if (paidToBank > 0) {
                account.setBalance(account.getBalance() + paidToBank);
            }
        }

        long totalPaid = paidToSavings + paidToBank;
        if (totalPaid > 0) {
            long weightedOnline = Math.round(account.getInterestOnlineSeconds() * levelConfig.getOnlineInterestRate());
            long weightedOffline = Math.round(account.getInterestOfflineSeconds() * levelConfig.getOfflineInterestRate());
            long weightedTotal = weightedOnline + weightedOffline;
            long onlinePaid = weightedTotal > 0 ? Math.round(totalPaid * (weightedOnline / (double) weightedTotal)) : 0;
            long offlinePaid = Math.max(0, totalPaid - onlinePaid);
            plugin.getDatabase().logTransaction(new Transaction(
                    account.getPlayerUuid(),
                    Transaction.Type.INTEREST,
                    totalPaid,
                    payoutTime,
                    null
            ));
            notify(account, plugin.getConfigManager().msgRaw("interest-payout")
                    .replace("{amount}", plugin.getConfigManager().formatAmount(totalPaid))
                    .replace("{online}", plugin.getConfigManager().formatAmount(onlinePaid))
                    .replace("{offline}", plugin.getConfigManager().formatAmount(offlinePaid)));
        }

        if (totalPaid < earned) {
            String key = totalPaid > 0 ? "interest-partial-cap" : "interest-skipped-full";
            notify(account, plugin.getConfigManager().msgRaw(key));
        }
    }

    private void notify(BankAccount account, String message) {
        Player player = plugin.getServer().getPlayer(account.getPlayerUuid());
        if (player != null) {
            Sounds.interest(player);
            player.sendMessage(message);
        } else {
            plugin.getBankManager().queueNotification(account.getPlayerUuid(), message);
        }
    }

    public long getSecondsUntilNextPayout() {
        long now = now();
        return Math.max(0, nextPayoutAfter(now) - now);
    }

    public long getCurrentPayoutPreview(BankAccount account) {
        if (account == null) return 0;
        long earned = (long) Math.floor(account.getInterestAccrued());
        long maxPayout = plugin.getConfigManager().getMaxInterestPayout();
        if (maxPayout > 0) earned = Math.min(earned, maxPayout);
        return Math.max(0, earned);
    }

    public double getCurrentOnlinePercent(BankAccount account) {
        if (account == null || account.getLastInterestPayout() <= 0) return 0.0;
        long windowMinutes = Math.max(1, (nextPayoutAfter(account.getLastInterestPayout()) - account.getLastInterestPayout()) / 60);
        long onlineMinutes = account.getInterestOnlineSeconds() / 60;
        return Math.min(100.0, (onlineMinutes * 100.0) / windowMinutes);
    }

    public boolean hasMetOnlineRequirement(BankAccount account) {
        double required = plugin.getConfigManager().getRequiredOnlinePercent();
        return required <= 0 || getCurrentOnlinePercent(account) >= required;
    }

    private long now() {
        return System.currentTimeMillis() / 1000;
    }

    private long previousPayout(long epochSeconds) {
        return switch (plugin.getConfigManager().getInterestPayoutMode()) {
            case "HOURLY" -> previousHourlyPayout(epochSeconds);
            case "DAILY" -> previousDailyPayout(epochSeconds);
            case "MONTHLY" -> previousMonthlyPayout(epochSeconds);
            default -> previousWeeklyPayout(epochSeconds);
        };
    }

    private long nextPayoutAfter(long epochSeconds) {
        return switch (plugin.getConfigManager().getInterestPayoutMode()) {
            case "HOURLY" -> nextHourlyPayoutAfter(epochSeconds);
            case "DAILY" -> nextDailyPayoutAfter(epochSeconds);
            case "MONTHLY" -> nextMonthlyPayoutAfter(epochSeconds);
            default -> nextWeeklyPayoutAfter(epochSeconds);
        };
    }

    private long previousHourlyPayout(long epochSeconds) {
        ZoneId zone = plugin.getConfigManager().getInterestPayoutZone();
        long intervalSeconds = hourlyIntervalSeconds();
        long anchor = LocalDateTime.of(1970, 1, 1, 0, 0)
                .atZone(zone)
                .toEpochSecond();
        long elapsed = epochSeconds - anchor;
        long periods = Math.floorDiv(elapsed, intervalSeconds);
        return anchor + (periods * intervalSeconds);
    }

    private long nextHourlyPayoutAfter(long epochSeconds) {
        long previous = previousHourlyPayout(epochSeconds);
        long intervalSeconds = hourlyIntervalSeconds();
        return previous <= epochSeconds ? previous + intervalSeconds : previous;
    }

    private long hourlyIntervalSeconds() {
        long minutes = (plugin.getConfigManager().getInterestPayoutHour() * 60L)
                + plugin.getConfigManager().getInterestPayoutMinute();
        return Math.max(60L, minutes * 60L);
    }

    private long previousDailyPayout(long epochSeconds) {
        ZoneId zone = plugin.getConfigManager().getInterestPayoutZone();
        ZonedDateTime current = Instant.ofEpochSecond(epochSeconds).atZone(zone);
        ZonedDateTime candidate = current
                .withHour(plugin.getConfigManager().getInterestPayoutHour())
                .withMinute(plugin.getConfigManager().getInterestPayoutMinute())
                .withSecond(0)
                .withNano(0);
        if (candidate.toEpochSecond() > epochSeconds) {
            candidate = candidate.minusDays(1);
        }
        return candidate.toEpochSecond();
    }

    private long nextDailyPayoutAfter(long epochSeconds) {
        long previous = previousDailyPayout(epochSeconds);
        return previous <= epochSeconds ? Instant.ofEpochSecond(previous).atZone(plugin.getConfigManager().getInterestPayoutZone()).plusDays(1).toEpochSecond() : previous;
    }

    private long previousWeeklyPayout(long epochSeconds) {
        ZoneId zone = plugin.getConfigManager().getInterestPayoutZone();
        DayOfWeek day = plugin.getConfigManager().getInterestPayoutDay();
        ZonedDateTime current = Instant.ofEpochSecond(epochSeconds).atZone(zone);
        ZonedDateTime candidate = current.with(TemporalAdjusters.previousOrSame(day))
                .withHour(plugin.getConfigManager().getInterestPayoutHour())
                .withMinute(plugin.getConfigManager().getInterestPayoutMinute())
                .withSecond(0)
                .withNano(0);
        if (candidate.toEpochSecond() > epochSeconds) {
            candidate = candidate.minusWeeks(1);
        }
        return candidate.toEpochSecond();
    }

    private long nextWeeklyPayoutAfter(long epochSeconds) {
        ZoneId zone = plugin.getConfigManager().getInterestPayoutZone();
        DayOfWeek day = plugin.getConfigManager().getInterestPayoutDay();
        ZonedDateTime current = Instant.ofEpochSecond(epochSeconds).atZone(zone);
        ZonedDateTime candidate = current.with(TemporalAdjusters.nextOrSame(day))
                .withHour(plugin.getConfigManager().getInterestPayoutHour())
                .withMinute(plugin.getConfigManager().getInterestPayoutMinute())
                .withSecond(0)
                .withNano(0);
        if (candidate.toEpochSecond() <= epochSeconds) {
            candidate = candidate.plusWeeks(1);
        }
        return candidate.toEpochSecond();
    }

    private long previousMonthlyPayout(long epochSeconds) {
        ZoneId zone = plugin.getConfigManager().getInterestPayoutZone();
        ZonedDateTime current = Instant.ofEpochSecond(epochSeconds).atZone(zone);
        ZonedDateTime candidate = monthlyCandidate(current.getYear(), current.getMonthValue(), zone);
        if (candidate.toEpochSecond() > epochSeconds) {
            ZonedDateTime previousMonth = current.minusMonths(1);
            candidate = monthlyCandidate(previousMonth.getYear(), previousMonth.getMonthValue(), zone);
        }
        return candidate.toEpochSecond();
    }

    private long nextMonthlyPayoutAfter(long epochSeconds) {
        ZoneId zone = plugin.getConfigManager().getInterestPayoutZone();
        ZonedDateTime current = Instant.ofEpochSecond(epochSeconds).atZone(zone);
        ZonedDateTime candidate = monthlyCandidate(current.getYear(), current.getMonthValue(), zone);
        if (candidate.toEpochSecond() <= epochSeconds) {
            ZonedDateTime nextMonth = current.plusMonths(1);
            candidate = monthlyCandidate(nextMonth.getYear(), nextMonth.getMonthValue(), zone);
        }
        return candidate.toEpochSecond();
    }

    private ZonedDateTime monthlyCandidate(int year, int month, ZoneId zone) {
        LocalDate date = LocalDate.of(year, month, 1);
        if (plugin.getConfigManager().isMonthlyPayoutLastDay()) {
            date = date.withDayOfMonth(date.lengthOfMonth());
        }
        LocalTime time = LocalTime.of(
                plugin.getConfigManager().getInterestPayoutHour(),
                plugin.getConfigManager().getInterestPayoutMinute()
        );
        return ZonedDateTime.of(date, time, zone);
    }

    private long safeAdd(long current, long amount) {
        long result = current + amount;
        if (amount > 0 && result < current) return Long.MAX_VALUE;
        return result;
    }
}
