package com.fraudflux.common.event;

import java.time.Instant;
import java.util.List;

public class RiskResult {

    private String transactionId;
    private String userId;
    private double riskScore;
    private List<String> fraudFlags;
    private Instant timestamp;

    public RiskResult() {}

    public RiskResult(String transactionId, String userId, double riskScore, List<String> fraudFlags) {
        this.transactionId = transactionId;
        this.userId = userId;
        this.riskScore = riskScore;
        this.fraudFlags = fraudFlags;
        this.timestamp = Instant.now();
    }

    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public double getRiskScore() { return riskScore; }
    public void setRiskScore(double riskScore) { this.riskScore = riskScore; }

    public List<String> getFraudFlags() { return fraudFlags; }
    public void setFraudFlags(List<String> fraudFlags) { this.fraudFlags = fraudFlags; }

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }
}
