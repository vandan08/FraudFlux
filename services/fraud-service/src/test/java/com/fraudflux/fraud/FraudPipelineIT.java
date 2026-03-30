package com.fraudflux.fraud;

import com.fraudflux.common.constants.KafkaTopics;
import com.fraudflux.common.enums.FraudFlag;
import com.fraudflux.common.event.FraudResult;
import com.fraudflux.common.event.TransactionEvent;
import com.fraudflux.common.kafka.KafkaSupport;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.context.SpringBootTest;
import org.testcontainers.DockerClientFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end test of the fraud stage against real Kafka and Redis containers.
 *
 * Unit tests cover the detectors in isolation; this covers what they cannot —
 * serialization across the wire, listener wiring, the Redis-backed sliding
 * window, and the idempotency guard suppressing a duplicate delivery.
 *
 * Runs under `mvn verify` (failsafe), not `mvn test`, and skips itself where
 * Docker is unreachable so a machine without it still gets a green build.
 */
@SpringBootTest
@Testcontainers
@EnabledIf(value = "dockerAvailable", disabledReason = "Docker is not reachable from this JVM")
class FraudPipelineIT {

    private static final Duration POLL_TIMEOUT = Duration.ofSeconds(20);

    static boolean dockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable t) {
            return false;
        }
    }

    @Container
    static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.5.0"));

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    private static KafkaTemplate<String, TransactionEvent> producer;
    private static Consumer<String, FraudResult> fraudResultConsumer;

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @BeforeAll
    static void openClients() {
        producer = new KafkaTemplate<>(KafkaSupport.producerFactory(KAFKA.getBootstrapServers()));
        fraudResultConsumer = KafkaSupport
                .<FraudResult>consumerFactory(KAFKA.getBootstrapServers(), "it-verifier", FraudResult.class)
                .createConsumer();
        fraudResultConsumer.subscribe(List.of(KafkaTopics.FRAUD_RESULTS));
    }

    @AfterAll
    static void closeClients() {
        if (fraudResultConsumer != null) {
            fraudResultConsumer.close();
        }
    }

    @Test
    void shouldFlagHighAmountTransaction() {
        String transactionId = publish(transaction("user-high", new BigDecimal("50000"), "India"), false);

        FraudResult result = awaitResultFor(transactionId);

        assertNotNull(result, "fraud-results should carry a verdict for " + transactionId);
        assertTrue(result.getFraudFlags().contains(FraudFlag.HIGH_AMOUNT.name()),
                "expected HIGH_AMOUNT, got " + result.getFraudFlags());
    }

    @Test
    void shouldFlagVelocityBreach_WhenUserBurstsThroughTheWindow() {
        String userId = "user-burst-" + UUID.randomUUID();
        String lastId = null;
        for (int i = 0; i < 6; i++) {
            lastId = publish(transaction(userId, new BigDecimal("10"), "India"), false);
        }

        FraudResult result = awaitResultFor(lastId);

        assertNotNull(result);
        assertTrue(result.getFraudFlags().contains(FraudFlag.VELOCITY_BREACH.name()),
                "6 transactions inside the 10s window should breach velocity, got "
                        + result.getFraudFlags());
    }

    @Test
    void shouldFlagLocationDrift_WhenUserJumpsCountry() {
        String userId = "user-drift-" + UUID.randomUUID();
        publish(transaction(userId, new BigDecimal("10"), "India"), false);
        String movedId = publish(transaction(userId, new BigDecimal("10"), "US"), false);

        FraudResult result = awaitResultFor(movedId);

        assertNotNull(result);
        assertTrue(result.getFraudFlags().contains(FraudFlag.LOCATION_ANOMALY.name()),
                "India to US should register as behaviour drift, got " + result.getFraudFlags());
    }

    @Test
    void shouldSuppressDuplicateDelivery_ButHonourAnExplicitReplay() {
        TransactionEvent event = transaction("user-dup-" + UUID.randomUUID(),
                new BigDecimal("20000"), "India");

        publish(event, false);
        assertNotNull(awaitResultFor(event.getTransactionId()), "first delivery should be analysed");

        // Same transactionId again: the idempotency guard must swallow it.
        publish(event, false);
        assertNull(pollFor(event.getTransactionId(), Duration.ofSeconds(6)),
                "a duplicate delivery must not produce a second fraud result");

        // The replay header is the documented escape hatch for reprocessing.
        publish(event, true);
        assertNotNull(awaitResultFor(event.getTransactionId()),
                "a replayed record must be reprocessed despite the guard");
    }

    // ──────────────────────────── helpers ────────────────────────────

    private TransactionEvent transaction(String userId, BigDecimal amount, String location) {
        return new TransactionEvent(UUID.randomUUID().toString(), userId, amount, location, Instant.now());
    }

    private String publish(TransactionEvent event, boolean replay) {
        ProducerRecord<String, TransactionEvent> record = new ProducerRecord<>(
                KafkaTopics.TRANSACTION_EVENTS, event.getTransactionId(), event);
        if (replay) {
            record.headers().add(new RecordHeader(KafkaTopics.REPLAY_HEADER,
                    "true".getBytes(StandardCharsets.UTF_8)));
        }
        producer.send(record);
        producer.flush();
        return event.getTransactionId();
    }

    private FraudResult awaitResultFor(String transactionId) {
        return pollFor(transactionId, POLL_TIMEOUT);
    }

    /** Polls fraud-results until a verdict for this transaction shows up, or the deadline passes. */
    private FraudResult pollFor(String transactionId, Duration timeout) {
        Instant deadline = Instant.now().plus(timeout);
        List<FraudResult> seen = new ArrayList<>();
        while (Instant.now().isBefore(deadline)) {
            ConsumerRecords<String, FraudResult> records =
                    fraudResultConsumer.poll(Duration.ofMillis(500));
            for (ConsumerRecord<String, FraudResult> record : records) {
                seen.add(record.value());
                if (transactionId.equals(record.value().getTransactionId())) {
                    return record.value();
                }
            }
        }
        return null;
    }
}
