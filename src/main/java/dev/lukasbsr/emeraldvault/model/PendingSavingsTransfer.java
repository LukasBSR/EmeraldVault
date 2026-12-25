package dev.lukasbsr.emeraldvault.model;

import java.util.UUID;

public class PendingSavingsTransfer {

    public enum Type {
        DEPOSIT, WITHDRAW
    }

    private final long id;
    private final UUID playerUuid;
    private final Type type;
    private final long amount;
    private final long unlockTime;
    private final long createdAt;

    public PendingSavingsTransfer(long id, UUID playerUuid, Type type, long amount, long unlockTime, long createdAt) {
        this.id = id;
        this.playerUuid = playerUuid;
        this.type = type;
        this.amount = amount;
        this.unlockTime = unlockTime;
        this.createdAt = createdAt;
    }

    public PendingSavingsTransfer(UUID playerUuid, Type type, long amount, long unlockTime, long createdAt) {
        this(0, playerUuid, type, amount, unlockTime, createdAt);
    }

    public long getId() { return id; }
    public UUID getPlayerUuid() { return playerUuid; }
    public Type getType() { return type; }
    public long getAmount() { return amount; }
    public long getUnlockTime() { return unlockTime; }
    public long getCreatedAt() { return createdAt; }
}
