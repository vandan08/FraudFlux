package com.fraudflux.risk.config;

import com.fraudflux.common.event.FraudResult;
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

    private static final String GROUP_ID = "risk-service-group";

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Bean
    public ConsumerFactory<String, FraudResult> fraudResultConsumerFactory() {
        return KafkaSupport.consumerFactory(bootstrapServers, GROUP_ID, FraudResult.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, FraudResult> fraudResultListenerFactory() {
        return KafkaSupport.listenerFactory(fraudResultConsumerFactory(), dlqKafkaTemplate());
    }

    @Bean
    public ProducerFactory<String, RiskResult> riskResultProducerFactory() {
        return KafkaSupport.producerFactory(bootstrapServers);
    }

    @Bean
    public KafkaTemplate<String, RiskResult> kafkaTemplate() {
        return new KafkaTemplate<>(riskResultProducerFactory());
    }

    @Bean
    public KafkaTemplate<String, Object> dlqKafkaTemplate() {
        return new KafkaTemplate<>(KafkaSupport.dlqProducerFactory(bootstrapServers));
    }
}
