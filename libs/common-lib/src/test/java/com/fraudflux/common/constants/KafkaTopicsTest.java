package com.fraudflux.common.constants;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KafkaTopicsTest {

    @Test
    void shouldDeriveDlqName() {
        assertEquals("transaction-events.dlq", KafkaTopics.dlqFor(KafkaTopics.TRANSACTION_EVENTS));
        assertEquals("fraud-results.dlq", KafkaTopics.dlqFor(KafkaTopics.FRAUD_RESULTS));
    }

    @Test
    void shouldNotDoubleSuffix_WhenTopicIsAlreadyADlq() {
        assertEquals("risk-results.dlq", KafkaTopics.dlqFor(KafkaTopics.RISK_RESULTS_DLQ));
    }

    @Test
    void dlqConstantsShouldMatchDerivedNames() {
        assertEquals(KafkaTopics.DECISION_RESULTS_DLQ, KafkaTopics.dlqFor(KafkaTopics.DECISION_RESULTS));
    }
}
