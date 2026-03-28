package com.fraudflux.common.event;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.Instant;

public class TransactionEvent {

    private String transactionId;
    private String userId;
    private BigDecimal amount;
    private String location;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant timestamp;

    public TransactionEvent() {}

    public TransactionEvent(String transactionId, String userId, BigDecimal amount,
                            String location, Instant timestamp) {
        this.transactionId = transactionId;
        this.userId = userId;
        this.amount = amount;
        this.location = location;
        this.timestamp = timestamp;
    }

    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }

    @Override
    public String toString() {
        return "TransactionEvent{" +
                "transactionId='" + transactionId + '\'' +
                ", userId='" + userId + '\'' +
                ", amount=" + amount +
                ", location='" + location + '\'' +
                ", timestamp=" + timestamp +
                '}';
    }
}
