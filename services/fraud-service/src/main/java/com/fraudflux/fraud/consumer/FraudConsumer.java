package com.fraudflux.fraud.consumer;

import com.fraudflux.common.constants.KafkaTopics;
import com.fraudflux.common.event.FraudResult;
import com.fraudflux.common.event.TransactionEvent;
import com.fraudflux.fraud.engine.FraudAnalysisEngine;
import com.fraudflux.fraud.idempotency.IdempotencyGuard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

@Service
public class FraudConsumer {

    private static final Logger log = LoggerFactory.getLogger(FraudConsumer.class);

    private final FraudAnalysisEngine fraudEngine;
    private final IdempotencyGuard idempotencyGuard;
    private final KafkaTemplate<String, FraudResult> kafkaTemplate;

    public FraudConsumer(FraudAnalysisEngine fraudEngine,
                         IdempotencyGuard idempotencyGuard,
                         KafkaTemplate<String, FraudResult> kafkaTemplate) {
        this.fraudEngine = fraudEngine;
        this.idempotencyGuard = idempotencyGuard;
        this.kafkaTemplate = kafkaTemplate;
    }

    @KafkaListener(
            topics = KafkaTopics.TRANSACTION_EVENTS,
            groupId = "fraud-service-group",
            containerFactory = "transactionEventListenerFactory"
    )
    public void consume(TransactionEvent event,
                        @Header(name = KafkaTopics.REPLAY_HEADER, required = false) byte[] replayHeader) {

        String transactionId = event.getTransactionId();
        boolean isReplay = replayHeader != null;

        if (isReplay) {
            // An operator asked for this transaction to be re-evaluated, so the
            // previous claim is intentionally dropped before re-analysing.
            log.info("Replay requested for txn {} — bypassing idempotency guard", transactionId);
            idempotencyGuard.release(transactionId);
        }

        if (!idempotencyGuard.claim(transactionId)) {
            return;
        }

        log.info("Fraud service received transaction: {}", transactionId);

        try {
            FraudResult result = fraudEngine.analyze(event);

            kafkaTemplate.send(KafkaTopics.FRAUD_RESULTS, transactionId, result);
            log.info("Fraud result published for txn: {}", transactionId);
        } catch (Exception e) {
            // Release the claim so the redelivery is processed rather than
            // silently swallowed as a duplicate.
            idempotencyGuard.release(transactionId);
            log.error("Error processing fraud analysis for txn {}: {}",
                    transactionId, e.getMessage(), e);
            throw e; // hand off to the retry/DLQ error handler
        }
    }
}
