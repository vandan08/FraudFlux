package com.fraudflux.transaction.config;

import com.fraudflux.common.constants.KafkaTopics;
import com.fraudflux.common.event.TransactionEvent;
import com.fraudflux.common.kafka.KafkaSupport;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

@Configuration
public class KafkaProducerConfig {

    /**
     * Pipeline topics are partitioned so consumer groups can scale out; records
     * are keyed by transactionId, which keeps per-transaction ordering intact
     * across partitions. DLQs stay single-partition — they are read by humans.
     */
    private static final int PIPELINE_PARTITIONS = 3;
    private static final int DLQ_PARTITIONS = 1;
    private static final short REPLICAS = 1;

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Bean
    public ProducerFactory<String, TransactionEvent> producerFactory() {
        return KafkaSupport.producerFactory(bootstrapServers);
    }

    @Bean
    public KafkaTemplate<String, TransactionEvent> kafkaTemplate() {
        return new KafkaTemplate<>(producerFactory());
    }

    // ── Topic declarations (created by KafkaAdmin on startup) ──

    @Bean
    public NewTopic transactionEventsTopic() {
        return pipelineTopic(KafkaTopics.TRANSACTION_EVENTS);
    }

    @Bean
    public NewTopic fraudResultsTopic() {
        return pipelineTopic(KafkaTopics.FRAUD_RESULTS);
    }

    @Bean
    public NewTopic riskResultsTopic() {
        return pipelineTopic(KafkaTopics.RISK_RESULTS);
    }

    @Bean
    public NewTopic decisionResultsTopic() {
        return pipelineTopic(KafkaTopics.DECISION_RESULTS);
    }

    @Bean
    public NewTopic transactionEventsDlqTopic() {
        return dlqTopic(KafkaTopics.TRANSACTION_EVENTS_DLQ);
    }

    @Bean
    public NewTopic fraudResultsDlqTopic() {
        return dlqTopic(KafkaTopics.FRAUD_RESULTS_DLQ);
    }

    @Bean
    public NewTopic riskResultsDlqTopic() {
        return dlqTopic(KafkaTopics.RISK_RESULTS_DLQ);
    }

    @Bean
    public NewTopic decisionResultsDlqTopic() {
        return dlqTopic(KafkaTopics.DECISION_RESULTS_DLQ);
    }

    private NewTopic pipelineTopic(String name) {
        return TopicBuilder.name(name).partitions(PIPELINE_PARTITIONS).replicas(REPLICAS).build();
    }

    private NewTopic dlqTopic(String name) {
        return TopicBuilder.name(name).partitions(DLQ_PARTITIONS).replicas(REPLICAS).build();
    }
}
