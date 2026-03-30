package com.fraudflux.fraud.engine;

import com.fraudflux.common.enums.FraudFlag;
import com.fraudflux.common.event.FraudResult;
import com.fraudflux.common.event.TransactionEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Core Fraud Analysis Engine.
 * Combines velocity detection, behavior drift, and amount checks
 * to produce a composite fraud analysis result.
 */
@Component
public class FraudAnalysisEngine {

    private static final Logger log = LoggerFactory.getLogger(FraudAnalysisEngine.class);
    private static final BigDecimal HIGH_AMOUNT_THRESHOLD = new BigDecimal("10000");

    private final VelocityDetector velocityDetector;
    private final BehaviorDriftDetector behaviorDriftDetector;

    public FraudAnalysisEngine(VelocityDetector velocityDetector,
                               BehaviorDriftDetector behaviorDriftDetector) {
        this.velocityDetector = velocityDetector;
        this.behaviorDriftDetector = behaviorDriftDetector;
    }

    public FraudResult analyze(TransactionEvent event) {
        List<String> flags = new ArrayList<>();
        String userId = event.getUserId();

        // 1. Sliding window velocity check
        int velocityCount = velocityDetector.recordAndCount(
                userId, event.getTransactionId(), event.getTimestamp());
        boolean velocityBreach = velocityDetector.isVelocityBreach(velocityCount);
        if (velocityBreach) {
            flags.add(FraudFlag.VELOCITY_BREACH.name());
            log.warn("VELOCITY_BREACH for user {}: {} txns in window", userId, velocityCount);
        }

        // 2. Behavior drift (location anomaly)
        boolean locationAnomaly = behaviorDriftDetector.detectDrift(userId, event.getLocation());
        if (locationAnomaly) {
            flags.add(FraudFlag.LOCATION_ANOMALY.name());
        }

        // 3. High amount check
        boolean highAmount = event.getAmount().compareTo(HIGH_AMOUNT_THRESHOLD) > 0;
        if (highAmount) {
            flags.add(FraudFlag.HIGH_AMOUNT.name());
            log.warn("HIGH_AMOUNT for user {}: {}", userId, event.getAmount());
        }

        FraudResult result = new FraudResult(
                event.getTransactionId(),
                userId,
                flags,
                velocityCount,
                locationAnomaly,
                highAmount
        );

        log.info("Fraud analysis for txn {}: flags={}", event.getTransactionId(), flags);
        return result;
    }
}
