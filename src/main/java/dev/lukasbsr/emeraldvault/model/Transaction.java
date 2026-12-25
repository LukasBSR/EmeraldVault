package dev.lukasbsr.emeraldvault.model;

import java.util.UUID;

public class Transaction {

    public enum Type {
        DEPOSIT, WITHDRAW, TRANSFER_OUT, TRANSFER_IN,
        INTEREST, INTEREST_ACCOUNT_DEPOSIT, INTEREST_ACCOUNT_WITHDRAW,
        ADMIN_ADD, ADMIN_REMOVE, ADMIN_SET, BANK_FUNDED_TRADE
    }

    private final UUID playerUuid;
    private final Type type;
    private final long amount;
    private final long timestamp;
    private final String relatedPlayer; // for transfers, null otherwise

    public Transaction(UUID playerUuid, Type type, long amount, long timestamp, String relatedPlayer) {
        this.playerUuid = playerUuid;
        this.type = type;
        this.amount = amount;
        this.timestamp = timestamp;
        this.relatedPlayer = relatedPlayer;
    }

    public UUID getPlayerUuid() { return playerUuid; }
    public Type getType() { return type; }
    public long getAmount() { return amount; }
    public long getTimestamp() { return timestamp; }
    public String getRelatedPlayer() { return relatedPlayer; }
}
