package com.fraudflux.decision.config;

import com.fraudflux.common.event.DecisionResult;
import com.fraudflux.common.event.RiskResult;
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

    private static final String GROUP_ID = "decision-service-group";

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Bean
    public ConsumerFactory<String, RiskResult> riskResultConsumerFactory() {
        return KafkaSupport.consumerFactory(bootstrapServers, GROUP_ID, RiskResult.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, RiskResult> riskResultListenerFactory() {
        return KafkaSupport.listenerFactory(riskResultConsumerFactory(), dlqKafkaTemplate());
    }

    @Bean
    public ProducerFactory<String, DecisionResult> decisionResultProducerFactory() {
        return KafkaSupport.producerFactory(bootstrapServers);
    }

    @Bean
    public KafkaTemplate<String, DecisionResult> kafkaTemplate() {
        return new KafkaTemplate<>(decisionResultProducerFactory());
    }

    @Bean
    public KafkaTemplate<String, Object> dlqKafkaTemplate() {
        return new KafkaTemplate<>(KafkaSupport.dlqProducerFactory(bootstrapServers));
    }
}
