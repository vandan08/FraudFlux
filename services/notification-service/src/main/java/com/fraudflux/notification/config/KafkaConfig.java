package com.fraudflux.notification.config;

import com.fraudflux.common.event.DecisionResult;
import com.fraudflux.common.kafka.KafkaSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;

@Configuration
public class KafkaConfig {

    private static final String GROUP_ID = "notification-service-group";

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Bean
    public ConsumerFactory<String, DecisionResult> decisionResultConsumerFactory() {
        return KafkaSupport.consumerFactory(bootstrapServers, GROUP_ID, DecisionResult.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, DecisionResult> decisionResultListenerFactory() {
        return KafkaSupport.listenerFactory(decisionResultConsumerFactory(), dlqKafkaTemplate());
    }

    @Bean
    public KafkaTemplate<String, Object> dlqKafkaTemplate() {
        return new KafkaTemplate<>(KafkaSupport.dlqProducerFactory(bootstrapServers));
    }
}
