package com.fraudflux.common.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Inbound transaction submission. Constraints are enforced at the edge so a
 * malformed request is rejected with a 400 instead of becoming a poison pill
 * that every downstream consumer has to cope with.
 */
public class TransactionRequest {

    @NotBlank(message = "userId is required")
    @Size(max = 64, message = "userId must be at most 64 characters")
    private String userId;

    @NotNull(message = "amount is required")
    @DecimalMin(value = "0.01", message = "amount must be greater than zero")
    @Digits(integer = 12, fraction = 2, message = "amount must have at most 12 digits and 2 decimals")
    private BigDecimal amount;

    @NotBlank(message = "location is required")
    @Size(max = 64, message = "location must be at most 64 characters")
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
