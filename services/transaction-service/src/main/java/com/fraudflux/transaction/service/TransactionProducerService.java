package com.fraudflux.transaction.service;

import com.fraudflux.common.constants.KafkaTopics;
import com.fraudflux.common.event.TransactionEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

@Service
public class TransactionProducerService {

    private static final Logger log = LoggerFactory.getLogger(TransactionProducerService.class);
    private final KafkaTemplate<String, TransactionEvent> kafkaTemplate;

    public TransactionProducerService(KafkaTemplate<String, TransactionEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishTransaction(TransactionEvent event) {
        log.info("Publishing transaction event: {}", event.getTransactionId());

        CompletableFuture<SendResult<String, TransactionEvent>> future =
                kafkaTemplate.send(KafkaTopics.TRANSACTION_EVENTS, event.getTransactionId(), event);

        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish transaction {}: {}", event.getTransactionId(), ex.getMessage());
            } else {
                log.info("Transaction {} published to partition {} offset {}",
                        event.getTransactionId(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
    }
}
