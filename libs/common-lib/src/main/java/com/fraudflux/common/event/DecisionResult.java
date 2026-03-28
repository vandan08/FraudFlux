package com.fraudflux.common.event;

import java.time.Instant;
import java.util.List;

public class DecisionResult {

    private String transactionId;
    private String userId;
    private String status;
    private double riskScore;
    private List<String> fraudFlags;
    private String reason;
    private Instant timestamp;

    public DecisionResult() {}

    public DecisionResult(String transactionId, String userId, String status,
                          double riskScore, List<String> fraudFlags, String reason) {
        this.transactionId = transactionId;
        this.userId = userId;
        this.status = status;
        this.riskScore = riskScore;
        this.fraudFlags = fraudFlags;
        this.reason = reason;
        this.timestamp = Instant.now();
    }

    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public double getRiskScore() { return riskScore; }
    public void setRiskScore(double riskScore) { this.riskScore = riskScore; }

    public List<String> getFraudFlags() { return fraudFlags; }
    public void setFraudFlags(List<String> fraudFlags) { this.fraudFlags = fraudFlags; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }
}
