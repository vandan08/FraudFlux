package com.fraudflux.audit.controller;

import com.fraudflux.audit.dto.ReplayResponse;
import com.fraudflux.audit.entity.AuditEvent;
import com.fraudflux.audit.mapper.TransactionSummaryMapper;
import com.fraudflux.audit.repository.TransactionSummaryRepository;
import com.fraudflux.audit.service.ReplayService;
import com.fraudflux.common.dto.TransactionResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
public class AuditController {

    private final TransactionSummaryRepository summaryRepository;
    private final TransactionSummaryMapper mapper;
    private final ReplayService replayService;

    public AuditController(TransactionSummaryRepository summaryRepository,
                           TransactionSummaryMapper mapper,
                           ReplayService replayService) {
        this.summaryRepository = summaryRepository;
        this.mapper = mapper;
        this.replayService = replayService;
    }

    /**
     * CQRS Read Model — Get transaction by ID.
     */
    @GetMapping("/transactions/{id}")
    public ResponseEntity<TransactionResponse> getTransaction(@PathVariable String id) {
        return summaryRepository.findById(id)
                .map(mapper::toResponse)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * CQRS Read Model — List all transactions (most recent first).
     */
    @GetMapping("/transactions")
    public ResponseEntity<List<TransactionResponse>> getAllTransactions() {
        List<TransactionResponse> responses = summaryRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(mapper::toResponse)
                .collect(Collectors.toList());
        return ResponseEntity.ok(responses);
    }

    /**
     * Event Replay — Get all raw events for a transaction.
     */
    @GetMapping("/replay/{transactionId}")
    public ResponseEntity<List<AuditEvent>> getEventHistory(@PathVariable String transactionId) {
        List<AuditEvent> events = replayService.history(transactionId);
        return events.isEmpty()
                ? ResponseEntity.notFound().build()
                : ResponseEntity.ok(events);
    }

    /**
     * Event Replay — Republish the original transaction event so the whole
     * pipeline recomputes fraud, risk, and decision against current rules.
     */
    @PostMapping("/replay/{transactionId}")
    public ResponseEntity<ReplayResponse> replayTransaction(@PathVariable String transactionId) {
        return replayService.replay(transactionId)
                .map(outcome -> ResponseEntity.accepted().body(new ReplayResponse(
                        transactionId,
                        outcome.eventsFound(),
                        outcome.topic(),
                        "Transaction republished for reprocessing")))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ReplayResponse(
                        transactionId, 0, null,
                        "No replayable transaction event found for " + transactionId)));
    }

    @ExceptionHandler(ReplayService.ReplayFailedException.class)
    public ResponseEntity<ReplayResponse> handleReplayFailure(ReplayService.ReplayFailedException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(new ReplayResponse(null, 0, null, e.getMessage()));
    }
}
