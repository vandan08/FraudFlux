package com.fraudflux.fraud.config;

import com.fraudflux.common.event.FraudResult;
import com.fraudflux.common.event.TransactionEvent;
import com.fraudflux.common.kafka.KafkaSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

@Configuration
public class KafkaConfig {

    private static final String GROUP_ID = "fraud-service-group";

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    // ── Consumer: TransactionEvent (retry ×3, then transaction-events.dlq) ──

    @Bean
    public ConsumerFactory<String, TransactionEvent> transactionEventConsumerFactory() {
        return KafkaSupport.consumerFactory(bootstrapServers, GROUP_ID, TransactionEvent.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, TransactionEvent> transactionEventListenerFactory() {
        return KafkaSupport.listenerFactory(transactionEventConsumerFactory(), dlqKafkaTemplate());
    }

    // ── Producer: FraudResult ──

    @Bean
    public ProducerFactory<String, FraudResult> fraudResultProducerFactory() {
        return KafkaSupport.producerFactory(bootstrapServers);
    }

    @Bean
    public KafkaTemplate<String, FraudResult> kafkaTemplate() {
        return new KafkaTemplate<>(fraudResultProducerFactory());
    }

    // ── Producer: dead letter records ──

    @Bean
    public KafkaTemplate<String, Object> dlqKafkaTemplate() {
        return new KafkaTemplate<>(KafkaSupport.dlqProducerFactory(bootstrapServers));
    }
}
