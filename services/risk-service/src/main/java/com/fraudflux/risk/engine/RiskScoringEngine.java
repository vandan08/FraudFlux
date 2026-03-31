package com.fraudflux.risk.engine;

import com.fraudflux.common.enums.FraudFlag;
import com.fraudflux.common.event.FraudResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Composite Risk Scoring Engine.
 *
 * Combines multiple fraud signals into a single risk score (0-100):
 *   - Velocity weight: 0.4 (burst transaction activity)
 *   - Amount weight:   0.3 (unusually high amounts)
 *   - Location weight: 0.3 (geographic anomalies)
 *
 * Score >= 70 → HIGH RISK (will be REJECTED by decision-service)
 * Score < 70  → LOW RISK (will be APPROVED)
 */
@Component
public class RiskScoringEngine {

    private static final Logger log = LoggerFactory.getLogger(RiskScoringEngine.class);

    private static final double VELOCITY_WEIGHT = 0.4;
    private static final double AMOUNT_WEIGHT = 0.3;
    private static final double LOCATION_WEIGHT = 0.3;

    public double computeRiskScore(FraudResult fraudResult) {
        double velocityScore = 0;
        double amountScore = 0;
        double locationScore = 0;

        // Velocity component: scale based on count (5+ is max risk)
        if (fraudResult.getFraudFlags().contains(FraudFlag.VELOCITY_BREACH.name())) {
            velocityScore = Math.min(100, fraudResult.getVelocityCount() * 20.0);
        }

        // Amount component
        if (fraudResult.isHighAmount()) {
            amountScore = 100;
        }

        // Location component
        if (fraudResult.isLocationAnomaly()) {
            locationScore = 100;
        }

        double compositeScore = (velocityScore * VELOCITY_WEIGHT)
                + (amountScore * AMOUNT_WEIGHT)
                + (locationScore * LOCATION_WEIGHT);

        // Clamp to 0-100
        compositeScore = Math.min(100, Math.max(0, compositeScore));

        log.info("Risk score for txn {}: velocity={}, amount={}, location={}, composite={}",
                fraudResult.getTransactionId(), velocityScore, amountScore, locationScore, compositeScore);

        return Math.round(compositeScore * 100.0) / 100.0;
    }
}
