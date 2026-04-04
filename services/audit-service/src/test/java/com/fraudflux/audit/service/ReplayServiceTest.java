package com.fraudflux.audit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fraudflux.audit.entity.AuditEvent;
import com.fraudflux.audit.repository.AuditEventRepository;
import com.fraudflux.common.constants.KafkaTopics;
import com.fraudflux.common.event.TransactionEvent;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReplayServiceTest {

    private static final String TXN_ID = "txn-001";

    @Mock
    private AuditEventRepository auditEventRepository;

    @Mock
    private KafkaTemplate<String, TransactionEvent> replayKafkaTemplate;

    private ObjectMapper objectMapper;
    private ReplayService replayService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        replayService = new ReplayService(auditEventRepository, replayKafkaTemplate, objectMapper);
    }

    private AuditEvent storedTransactionCreated() throws Exception {
        TransactionEvent event = new TransactionEvent(
                TXN_ID, "user-001", new BigDecimal("5000"), "India", Instant.parse("2026-01-01T00:00:00Z"));
        return new AuditEvent(TXN_ID, ReplayService.TRANSACTION_CREATED,
                objectMapper.writeValueAsString(event));
    }

    @Test
    void shouldRepublishOriginalEvent_WithReplayHeader() throws Exception {
        when(auditEventRepository.findByTransactionIdOrderByCreatedAtAsc(TXN_ID))
                .thenReturn(List.of(storedTransactionCreated()));

        Optional<ReplayService.ReplayOutcome> outcome = replayService.replay(TXN_ID);

        assertTrue(outcome.isPresent());
        assertEquals(1, outcome.get().eventsFound());
        assertEquals(KafkaTopics.TRANSACTION_EVENTS, outcome.get().topic());

        ArgumentCaptor<ProducerRecord<String, TransactionEvent>> captor =
                ArgumentCaptor.forClass(ProducerRecord.class);
        verify(replayKafkaTemplate).send(captor.capture());

        ProducerRecord<String, TransactionEvent> record = captor.getValue();
        assertEquals(KafkaTopics.TRANSACTION_EVENTS, record.topic());
        assertEquals(TXN_ID, record.key());
        assertEquals("user-001", record.value().getUserId());
        assertEquals(new BigDecimal("5000"), record.value().getAmount());

        // Without this header the fraud service would discard the replay as a duplicate.
        var header = record.headers().lastHeader(KafkaTopics.REPLAY_HEADER);
        assertNotNull(header, "replayed records must carry the replay header");
        assertEquals("true", new String(header.value(), StandardCharsets.UTF_8));
    }

    @Test
    void shouldRecordReplayInTheAuditLog() throws Exception {
        when(auditEventRepository.findByTransactionIdOrderByCreatedAtAsc(TXN_ID))
                .thenReturn(List.of(storedTransactionCreated()));

        replayService.replay(TXN_ID);

        ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditEventRepository).save(captor.capture());
        assertEquals(ReplayService.REPLAY_REQUESTED, captor.getValue().getEventType());
        assertEquals(TXN_ID, captor.getValue().getTransactionId());
    }

    @Test
    void shouldReturnEmpty_WhenTransactionIsUnknown() {
        when(auditEventRepository.findByTransactionIdOrderByCreatedAtAsc(TXN_ID))
                .thenReturn(List.of());

        assertTrue(replayService.replay(TXN_ID).isEmpty());
        verify(replayKafkaTemplate, never()).send(any(ProducerRecord.class));
    }

    @Test
    void shouldReturnEmpty_WhenNoOriginalTransactionEventExists() {
        when(auditEventRepository.findByTransactionIdOrderByCreatedAtAsc(TXN_ID))
                .thenReturn(List.of(new AuditEvent(TXN_ID, "DECISION_MADE", "{}")));

        assertTrue(replayService.replay(TXN_ID).isEmpty());
        verify(replayKafkaTemplate, never()).send(any(ProducerRecord.class));
    }

    @Test
    void shouldFail_WhenStoredPayloadIsNotATransactionEvent() {
        when(auditEventRepository.findByTransactionIdOrderByCreatedAtAsc(TXN_ID))
                .thenReturn(List.of(new AuditEvent(TXN_ID, ReplayService.TRANSACTION_CREATED, "not-json")));

        assertThrows(ReplayService.ReplayFailedException.class, () -> replayService.replay(TXN_ID));
    }
}
