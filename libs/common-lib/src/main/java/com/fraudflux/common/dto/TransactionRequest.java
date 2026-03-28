package com.fraudflux.common.dto;

import java.math.BigDecimal;

public class TransactionRequest {

    private String userId;
    private BigDecimal amount;
    private String location;

    public TransactionRequest() {}

    public TransactionRequest(String userId, BigDecimal amount, String location) {
        this.userId = userId;
        this.amount = amount;
        this.location = location;
    }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
}
