package com.fraudflux.audit.consumer;

import com.fraudflux.audit.entity.AuditEvent;
import com.fraudflux.audit.entity.TransactionSummary;
import com.fraudflux.audit.mapper.TransactionSummaryMapper;
import com.fraudflux.audit.repository.AuditEventRepository;
import com.fraudflux.audit.repository.TransactionSummaryRepository;
import com.fraudflux.audit.websocket.TransactionWebSocketHandler;
import com.fraudflux.common.constants.KafkaTopics;
import com.fraudflux.common.enums.TransactionStatus;
import com.fraudflux.common.event.DecisionResult;
import com.fraudflux.common.event.FraudResult;
import com.fraudflux.common.event.RiskResult;
import com.fraudflux.common.event.TransactionEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * Audit consumer â€” listens to ALL Kafka topics in the pipeline.
 *
 * Writes two things: an append-only event log (audit_events, the source of
 * truth for replay) and the CQRS read model (transaction_summary, what the
 * dashboard queries). Every write is pushed to connected WebSocket clients.
 *
 * The read-model writes are idempotent by construction â€” the summary is keyed
 * by transactionId, so a redelivered event rewrites the same row rather than
 * creating a second one. In-flight results that arrive after a decision has
 * been recorded are ignored, so a late or out-of-order event cannot walk a
 * settled transaction backwards.
 */
@Service
public class AuditConsumer {

    private static final Logger log = LoggerFactory.getLogger(AuditConsumer.class);

    private final AuditEventRepository auditEventRepository;
    private final TransactionSummaryRepository summaryRepository;
    private final TransactionWebSocketHandler webSocketHandler;
    private final TransactionSummaryMapper mapper;
    private final ObjectMapper objectMapper;

    public AuditConsumer(AuditEventRepository auditEventRepository,
                         TransactionSummaryRepository summaryRepository,
                         TransactionWebSocketHandler webSocketHandler,
                         TransactionSummaryMapper mapper,
                         ObjectMapper objectMapper) {
        this.auditEventRepository = auditEventRepository;
        this.summaryRepository = summaryRepository;
        this.webSocketHandler = webSocketHandler;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = KafkaTopics.TRANSACTION_EVENTS,
            groupId = "audit-service-group",
            containerFactory = "transactionEventListenerFactory")
    public void consumeTransaction(TransactionEvent event) {
        log.info("Audit: received transaction event {}", event.getTransactionId());
        saveAuditEvent(event.getTransactionId(), "TRANSACTION_CREATED", event);

        // A replay re-delivers this event for an already-decided transaction:
        // reset it to PENDING and keep the original createdAt so the dashboard
        // shows the recompute in progress rather than a stale decision.
        TransactionSummary summary = summaryRepository.findById(event.getTransactionId())
                .orElseGet(TransactionSummary::new);

        summary.setTransactionId(event.getTransactionId());
        summary.setUserId(event.getUserId());
        summary.setAmount(event.getAmount());
        summary.setLocation(event.getLocation());
        summary.setStatus(TransactionStatus.PENDING.name());
        summary.setRiskScore(null);
        summary.setFraudFlags(null);
        summary.setReason(null);
        summary.setUpdatedAt(Instant.now());

        summaryRepository.save(summary);
        pushUpdate(summary);
    }

    @KafkaListener(topics = KafkaTopics.FRAUD_RESULTS,
            groupId = "audit-service-group",
            containerFactory = "fraudResultListenerFactory")
    public void consumeFraudResult(FraudResult result) {
        log.info("Audit: received fraud result for {}", result.getTransactionId());
        saveAuditEvent(result.getTransactionId(), "FRAUD_ANALYZED", result);

        updateIfNotSettled(result.getTransactionId(), summary ->
                summary.setFraudFlags(String.join(",", result.getFraudFlags())));
    }

    @KafkaListener(topics = KafkaTopics.RISK_RESULTS,
            groupId = "audit-service-group",
            containerFactory = "riskResultListenerFactory")
    public void consumeRiskResult(RiskResult result) {
        log.info("Audit: received risk result for {}", result.getTransactionId());
        saveAuditEvent(result.getTransactionId(), "RISK_SCORED", result);

        updateIfNotSettled(result.getTransactionId(), summary ->
                summary.setRiskScore(result.getRiskScore()));
    }

    @KafkaListener(topics = KafkaTopics.DECISION_RESULTS,
            groupId = "audit-service-group",
            containerFactory = "decisionResultListenerFactory")
    public void consumeDecision(DecisionResult result) {
        log.info("Audit: received decision for {}: {}", result.getTransactionId(), result.getStatus());
        saveAuditEvent(result.getTransactionId(), "DECISION_MADE", result);

        updateSummary(result.getTransactionId(), summary -> {
            summary.setStatus(result.getStatus());
            summary.setRiskScore(result.getRiskScore());
            summary.setReason(result.getReason());
            summary.setFraudFlags(String.join(",", result.getFraudFlags()));
        });
    }

    /**
     * Applies an in-flight mutation only while the transaction is still PENDING.
     * A decided transaction moves again only via an explicit replay, so a late
     * or out-of-order fraud/risk event cannot walk a settled row backwards.
     */
    private void updateIfNotSettled(String transactionId, Consumer<TransactionSummary> mutation) {
        summaryRepository.findById(transactionId).ifPresentOrElse(summary -> {
            if (isSettled(summary.getStatus())) {
                log.info("Audit: ignoring in-flight event for already-decided txn {} (status {})",
                        transactionId, summary.getStatus());
                return;
            }
            applyAndPublish(summary, mutation);
        }, () -> logMissingRow(transactionId));
    }

    /** Applies a mutation regardless of current status (decisions are authoritative). */
    private void updateSummary(String transactionId, Consumer<TransactionSummary> mutation) {
        summaryRepository.findById(transactionId).ifPresentOrElse(
                summary -> applyAndPublish(summary, mutation),
                () -> logMissingRow(transactionId));
    }

    private void applyAndPublish(TransactionSummary summary, Consumer<TransactionSummary> mutation) {
        mutation.accept(summary);
        summary.setUpdatedAt(Instant.now());
        summaryRepository.save(summary);
        pushUpdate(summary);
    }

    private static boolean isSettled(String status) {
        return TransactionStatus.APPROVED.name().equals(status)
                || TransactionStatus.REJECTED.name().equals(status);
    }

    private void logMissingRow(String transactionId) {
        log.warn("Audit: no read-model row for {} yet — event arrived before its transaction",
                transactionId);
    }

    private void saveAuditEvent(String transactionId, String eventType, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            AuditEvent auditEvent = new AuditEvent(transactionId, eventType, json);
            auditEventRepository.save(auditEvent);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize audit event for {}: {}", transactionId, e.getMessage());
        }
    }

    private void pushUpdate(TransactionSummary summary) {
        try {
            // Push the same DTO the REST endpoints return, so a WebSocket update
            // and a polled response are interchangeable on the client.
            String json = objectMapper.writeValueAsString(mapper.toResponse(summary));
            webSocketHandler.broadcast(json);
        } catch (JsonProcessingException e) {
            log.error("Failed to push WebSocket update: {}", e.getMessage());
        }
    }
}
