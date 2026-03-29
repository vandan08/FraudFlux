package com.fraudflux.transaction.controller;

import com.fraudflux.common.dto.TransactionRequest;
import com.fraudflux.common.event.TransactionEvent;
import com.fraudflux.transaction.service.TransactionProducerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionProducerService producerService;

    public TransactionController(TransactionProducerService producerService) {
        this.producerService = producerService;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> submitTransaction(
            @Valid @RequestBody TransactionRequest request) {

        String transactionId = UUID.randomUUID().toString();

        TransactionEvent event = new TransactionEvent(
                transactionId,
                request.getUserId(),
                request.getAmount(),
                request.getLocation(),
                Instant.now()
        );

        producerService.publishTransaction(event);

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of(
                "transactionId", transactionId,
                "status", "PENDING",
                "message", "Transaction submitted for processing"
        ));
    }
}
