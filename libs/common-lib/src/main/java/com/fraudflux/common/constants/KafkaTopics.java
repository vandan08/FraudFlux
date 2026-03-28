package com.fraudflux.common.constants;

public final class KafkaTopics {

    private KafkaTopics() {}

    public static final String TRANSACTION_EVENTS = "transaction-events";
    public static final String FRAUD_RESULTS = "fraud-results";
    public static final String RISK_RESULTS = "risk-results";
    public static final String DECISION_RESULTS = "decision-results";

    /** Suffix appended to a topic name to derive its dead letter queue. */
    public static final String DLQ_SUFFIX = ".dlq";

    // Dead Letter Queue topics
    public static final String TRANSACTION_EVENTS_DLQ = TRANSACTION_EVENTS + DLQ_SUFFIX;
    public static final String FRAUD_RESULTS_DLQ = FRAUD_RESULTS + DLQ_SUFFIX;
    public static final String RISK_RESULTS_DLQ = RISK_RESULTS + DLQ_SUFFIX;
    public static final String DECISION_RESULTS_DLQ = DECISION_RESULTS + DLQ_SUFFIX;

    /** Header set on replayed events so consumers can bypass idempotency guards. */
    public static final String REPLAY_HEADER = "X-Replay";

    public static String dlqFor(String topic) {
        return topic.endsWith(DLQ_SUFFIX) ? topic : topic + DLQ_SUFFIX;
    }
}
