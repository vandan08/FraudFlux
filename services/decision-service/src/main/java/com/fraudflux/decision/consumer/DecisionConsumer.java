package com.fraudflux.decision.consumer;

import com.fraudflux.common.constants.KafkaTopics;
import com.fraudflux.common.enums.TransactionStatus;
import com.fraudflux.common.event.DecisionResult;
import com.fraudflux.common.event.RiskResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class DecisionConsumer {

    private static final Logger log = LoggerFactory.getLogger(DecisionConsumer.class);
    private static final double REJECTION_THRESHOLD = 70.0;

    private final KafkaTemplate<String, DecisionResult> kafkaTemplate;

    public DecisionConsumer(KafkaTemplate<String, DecisionResult> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @KafkaListener(
            topics = KafkaTopics.RISK_RESULTS,
            groupId = "decision-service-group",
            containerFactory = "riskResultListenerFactory"
    )
    public void consume(RiskResult riskResult) {
        log.info("Decision service received risk result for txn {}: score={}",
                riskResult.getTransactionId(), riskResult.getRiskScore());

        try {
            String status;
            String reason;

            if (riskResult.getRiskScore() >= REJECTION_THRESHOLD) {
                status = TransactionStatus.REJECTED.name();
                reason = String.format("Risk score %.2f exceeds threshold %.2f. Flags: %s",
                        riskResult.getRiskScore(), REJECTION_THRESHOLD, riskResult.getFraudFlags());
            } else {
                status = TransactionStatus.APPROVED.name();
                reason = String.format("Risk score %.2f is within acceptable range",
                        riskResult.getRiskScore());
            }

            DecisionResult decision = new DecisionResult(
                    riskResult.getTransactionId(),
                    riskResult.getUserId(),
                    status,
                    riskResult.getRiskScore(),
                    riskResult.getFraudFlags(),
                    reason
            );

            kafkaTemplate.send(KafkaTopics.DECISION_RESULTS, riskResult.getTransactionId(), decision);
            log.info("Decision for txn {}: {} (score: {})",
                    riskResult.getTransactionId(), status, riskResult.getRiskScore());
        } catch (Exception e) {
            log.error("Error making decision for txn {}: {}",
                    riskResult.getTransactionId(), e.getMessage(), e);
            throw e;
        }
    }
}
