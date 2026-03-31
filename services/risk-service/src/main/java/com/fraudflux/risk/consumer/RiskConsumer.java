package com.fraudflux.risk.consumer;

import com.fraudflux.common.constants.KafkaTopics;
import com.fraudflux.common.event.FraudResult;
import com.fraudflux.common.event.RiskResult;
import com.fraudflux.risk.engine.RiskScoringEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class RiskConsumer {

    private static final Logger log = LoggerFactory.getLogger(RiskConsumer.class);

    private final RiskScoringEngine scoringEngine;
    private final KafkaTemplate<String, RiskResult> kafkaTemplate;

    public RiskConsumer(RiskScoringEngine scoringEngine,
                        KafkaTemplate<String, RiskResult> kafkaTemplate) {
        this.scoringEngine = scoringEngine;
        this.kafkaTemplate = kafkaTemplate;
    }

    @KafkaListener(
            topics = KafkaTopics.FRAUD_RESULTS,
            groupId = "risk-service-group",
            containerFactory = "fraudResultListenerFactory"
    )
    public void consume(FraudResult fraudResult) {
        log.info("Risk service received fraud result for txn: {}", fraudResult.getTransactionId());

        try {
            double riskScore = scoringEngine.computeRiskScore(fraudResult);

            RiskResult riskResult = new RiskResult(
                    fraudResult.getTransactionId(),
                    fraudResult.getUserId(),
                    riskScore,
                    fraudResult.getFraudFlags()
            );

            kafkaTemplate.send(KafkaTopics.RISK_RESULTS, fraudResult.getTransactionId(), riskResult);
            log.info("Risk result published for txn {}: score={}", fraudResult.getTransactionId(), riskScore);
        } catch (Exception e) {
            log.error("Error computing risk for txn {}: {}", fraudResult.getTransactionId(), e.getMessage(), e);
            throw e;
        }
    }
}
