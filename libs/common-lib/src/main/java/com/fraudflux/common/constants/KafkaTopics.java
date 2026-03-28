package com.fraudflux.common.constants;

public final class KafkaTopics {

    private KafkaTopics() {}

    public static final String TRANSACTION_EVENTS = "transaction-events";
    public static final String FRAUD_RESULTS = "fraud-results";
    public static final String RISK_RESULTS = "risk-results";
    public static final String DECISION_RESULTS = "decision-results";

    // Dead Letter Queue topics
    public static final String TRANSACTION_EVENTS_DLQ = "transaction-events.dlq";
    public static final String FRAUD_RESULTS_DLQ = "fraud-results.dlq";
    public static final String RISK_RESULTS_DLQ = "risk-results.dlq";
    public static final String DECISION_RESULTS_DLQ = "decision-results.dlq";
}
