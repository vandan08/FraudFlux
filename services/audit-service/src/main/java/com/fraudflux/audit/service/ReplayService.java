package com.fraudflux.audit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fraudflux.audit.entity.AuditEvent;
import com.fraudflux.audit.repository.AuditEventRepository;
import com.fraudflux.common.constants.KafkaTopics;
import com.fraudflux.common.event.TransactionEvent;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/**
 * Event replay — the debugging capability real fintech pipelines live on.
 *
 * The audit log is the system of record: every event that flowed through the
 * pipeline is stored with its full payload. Replaying takes the original
 * TRANSACTION_CREATED payload and republishes it onto transaction-events, so
 * the whole chain (fraud → risk → decision) recomputes against current rules.
 *
 * The republished record carries an {@code X-Replay} header, which tells the
 * fraud service to bypass its idempotency guard — without it the replay would
 * be correctly, and unhelpfully, discarded as a duplicate.
 */
@Service
public class ReplayService {

    private static final Logger log = LoggerFactory.getLogger(ReplayService.class);
    public static final String TRANSACTION_CREATED = "TRANSACTION_CREATED";
    public static final String REPLAY_REQUESTED = "REPLAY_REQUESTED";

    private final AuditEventRepository auditEventRepository;
    private final KafkaTemplate<String, TransactionEvent> replayKafkaTemplate;
    private final ObjectMapper objectMapper;

    public ReplayService(AuditEventRepository auditEventRepository,
                         KafkaTemplate<String, TransactionEvent> replayKafkaTemplate,
                         ObjectMapper objectMapper) {
        this.auditEventRepository = auditEventRepository;
        this.replayKafkaTemplate = replayKafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public List<AuditEvent> history(String transactionId) {
        return auditEventRepository.findByTransactionIdOrderByCreatedAtAsc(transactionId);
    }

    /**
     * Republishes the original transaction event for reprocessing.
     *
     * @return empty if the transaction has no stored TRANSACTION_CREATED event
     * @throws ReplayFailedException if the stored payload cannot be deserialized
     */
    public Optional<ReplayOutcome> replay(String transactionId) {
        List<AuditEvent> events = history(transactionId);
        if (events.isEmpty()) {
            return Optional.empty();
        }

        Optional<AuditEvent> origin = events.stream()
                .filter(e -> TRANSACTION_CREATED.equals(e.getEventType()))
                .findFirst();

        if (origin.isEmpty()) {
            log.warn("Cannot replay txn {}: no {} event in the audit log",
                    transactionId, TRANSACTION_CREATED);
            return Optional.empty();
        }

        TransactionEvent event;
        try {
            event = objectMapper.readValue(origin.get().getPayload(), TransactionEvent.class);
        } catch (Exception e) {
            throw new ReplayFailedException(
                    "Stored payload for " + transactionId + " is not a valid TransactionEvent", e);
        }

        ProducerRecord<String, TransactionEvent> record = new ProducerRecord<>(
                KafkaTopics.TRANSACTION_EVENTS, transactionId, event);
        record.headers().add(new RecordHeader(KafkaTopics.REPLAY_HEADER,
                "true".getBytes(StandardCharsets.UTF_8)));

        replayKafkaTemplate.send(record);
        auditEventRepository.save(new AuditEvent(transactionId, REPLAY_REQUESTED,
                origin.get().getPayload()));

        log.info("Replayed txn {} onto {} ({} events in audit log)",
                transactionId, KafkaTopics.TRANSACTION_EVENTS, events.size());

        return Optional.of(new ReplayOutcome(events.size(), KafkaTopics.TRANSACTION_EVENTS));
    }

    public record ReplayOutcome(int eventsFound, String topic) {}

    public static class ReplayFailedException extends RuntimeException {
        public ReplayFailedException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
