package com.fraudflux.audit.config;

import com.fraudflux.common.event.DecisionResult;
import com.fraudflux.common.event.FraudResult;
import com.fraudflux.common.event.RiskResult;
import com.fraudflux.common.event.TransactionEvent;
import com.fraudflux.common.kafka.KafkaSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

/**
 * The audit service consumes every topic in the pipeline (CQRS read side) and
 * produces back onto transaction-events when an operator triggers a replay.
 */
@Configuration
public class KafkaConfig {

    private static final String GROUP_ID = "audit-service-group";

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    // ── TransactionEvent ──

    @Bean
    public ConsumerFactory<String, TransactionEvent> transactionEventConsumerFactory() {
        return KafkaSupport.consumerFactory(bootstrapServers, GROUP_ID, TransactionEvent.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, TransactionEvent> transactionEventListenerFactory() {
        return KafkaSupport.listenerFactory(transactionEventConsumerFactory(), dlqKafkaTemplate());
    }

    // ── FraudResult ──

    @Bean
    public ConsumerFactory<String, FraudResult> fraudResultConsumerFactory() {
        return KafkaSupport.consumerFactory(bootstrapServers, GROUP_ID, FraudResult.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, FraudResult> fraudResultListenerFactory() {
        return KafkaSupport.listenerFactory(fraudResultConsumerFactory(), dlqKafkaTemplate());
    }

    // ── RiskResult ──

    @Bean
    public ConsumerFactory<String, RiskResult> riskResultConsumerFactory() {
        return KafkaSupport.consumerFactory(bootstrapServers, GROUP_ID, RiskResult.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, RiskResult> riskResultListenerFactory() {
        return KafkaSupport.listenerFactory(riskResultConsumerFactory(), dlqKafkaTemplate());
    }

    // ── DecisionResult ──

    @Bean
    public ConsumerFactory<String, DecisionResult> decisionResultConsumerFactory() {
        return KafkaSupport.consumerFactory(bootstrapServers, GROUP_ID, DecisionResult.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, DecisionResult> decisionResultListenerFactory() {
        return KafkaSupport.listenerFactory(decisionResultConsumerFactory(), dlqKafkaTemplate());
    }

    // ── Producers ──

    /** Used by the replay endpoint to republish a stored transaction event. */
    @Bean
    public ProducerFactory<String, TransactionEvent> replayProducerFactory() {
        return KafkaSupport.producerFactory(bootstrapServers);
    }

    @Bean
    public KafkaTemplate<String, TransactionEvent> replayKafkaTemplate() {
        return new KafkaTemplate<>(replayProducerFactory());
    }

    @Bean
    public KafkaTemplate<String, Object> dlqKafkaTemplate() {
        return new KafkaTemplate<>(KafkaSupport.dlqProducerFactory(bootstrapServers));
    }
}
