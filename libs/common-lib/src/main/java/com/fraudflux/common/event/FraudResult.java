package com.fraudflux.common.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public class FraudResult {

    private String transactionId;
    private String userId;
    private List<String> fraudFlags;
    private int velocityCount;
    private boolean locationAnomaly;
    private boolean highAmount;
    private BigDecimal amount;
    private Instant timestamp;

    public FraudResult() {}

    public FraudResult(String transactionId, String userId, List<String> fraudFlags,
                       int velocityCount, boolean locationAnomaly, boolean highAmount,
                       BigDecimal amount) {
        this.transactionId = transactionId;
        this.userId = userId;
        this.fraudFlags = fraudFlags;
        this.velocityCount = velocityCount;
        this.locationAnomaly = locationAnomaly;
        this.highAmount = highAmount;
        this.amount = amount;
        this.timestamp = Instant.now();
    }

    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public List<String> getFraudFlags() { return fraudFlags; }
    public void setFraudFlags(List<String> fraudFlags) { this.fraudFlags = fraudFlags; }

    public int getVelocityCount() { return velocityCount; }
    public void setVelocityCount(int velocityCount) { this.velocityCount = velocityCount; }

    public boolean isLocationAnomaly() { return locationAnomaly; }
    public void setLocationAnomaly(boolean locationAnomaly) { this.locationAnomaly = locationAnomaly; }

    public boolean isHighAmount() { return highAmount; }
    public void setHighAmount(boolean highAmount) { this.highAmount = highAmount; }

    /**
     * The transaction amount, carried so the risk service can score magnitude rather than
     * only the {@link #isHighAmount()} boolean. Null on records produced before this field
     * existed; scoring falls back to the boolean in that case.
     */
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }
}
