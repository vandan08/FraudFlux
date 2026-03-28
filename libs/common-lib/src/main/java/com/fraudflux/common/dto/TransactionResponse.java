package com.fraudflux.common.dto;

import java.util.List;

public class TransactionResponse {

    private String transactionId;
    private String userId;
    private String status;
    private double riskScore;
    private List<String> fraudFlags;
    private String reason;

    public TransactionResponse() {}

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
}
