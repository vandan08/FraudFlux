package com.fraudflux.audit.mapper;

import com.fraudflux.audit.entity.TransactionSummary;
import com.fraudflux.common.dto.TransactionResponse;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * Read model to API shape.
 *
 * Both the REST endpoints and the WebSocket broadcast go through here, so a
 * pushed update is byte-identical to a polled one. Broadcasting the entity
 * directly used to leak the storage shape — notably fraudFlags as a
 * comma-joined string, which the dashboard expects as an array.
 */
@Component
public class TransactionSummaryMapper {

    public TransactionResponse toResponse(TransactionSummary summary) {
        TransactionResponse response = new TransactionResponse();
        response.setTransactionId(summary.getTransactionId());
        response.setUserId(summary.getUserId());
        response.setStatus(summary.getStatus());
        response.setRiskScore(summary.getRiskScore() != null ? summary.getRiskScore() : 0.0);
        response.setReason(summary.getReason());
        response.setFraudFlags(splitFlags(summary.getFraudFlags()));
        return response;
    }

    private List<String> splitFlags(String flags) {
        if (flags == null || flags.isBlank()) {
            return List.of();
        }
        return Arrays.stream(flags.split(",")).map(String::trim).filter(f -> !f.isEmpty()).toList();
    }
}
