package com.fraudflux.risk.engine;

import com.fraudflux.common.constants.AmountThresholds;
import com.fraudflux.common.enums.FraudFlag;
import com.fraudflux.common.event.FraudResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Composite Risk Scoring Engine.
 *
 * Combines multiple fraud signals into a single risk score (0-100):
 *   - Velocity weight: 0.4 (burst transaction activity)
 *   - Amount weight:   0.35 (unusually high amounts)
 *   - Location weight: 0.35 (geographic anomalies)
 *
 * Score >= 70 → HIGH RISK (will be REJECTED by decision-service)
 * Score < 70  → LOW RISK (will be APPROVED)
 *
 * The weights deliberately sum to 1.1 rather than 1.0. Each signal is corroborating
 * evidence rather than a share of one quantity, so no single signal can reject on its own:
 * the largest single contribution is velocity at 40. All three at maximum would total 110,
 * which the clamp below caps at 100.
 *
 * The amount signal is a ramp, not a cliff. It contributes nothing at or below the
 * HIGH_AMOUNT threshold, jumps to half strength immediately above it (crossing the rule is
 * itself evidence), and climbs linearly to full strength at the ceiling. So a saturating
 * amount plus a location anomaly reaches exactly 70 and rejects, while a marginal one
 * paired with a single other signal does not — magnitude decides.
 */
@Component
public class RiskScoringEngine {

    private static final Logger log = LoggerFactory.getLogger(RiskScoringEngine.class);

    private static final double VELOCITY_WEIGHT = 0.4;
    private static final double AMOUNT_WEIGHT = 0.35;
    private static final double LOCATION_WEIGHT = 0.35;

    /** Score applied the moment an amount crosses the HIGH_AMOUNT threshold. */
    private static final double AMOUNT_RAMP_FLOOR = 50.0;
    private static final double AMOUNT_RAMP_CEILING = 100.0;

    public double computeRiskScore(FraudResult fraudResult) {
        double velocityScore = 0;
        double amountScore = 0;
        double locationScore = 0;

        // Velocity component: scale based on count (5+ is max risk)
        if (fraudResult.getFraudFlags().contains(FraudFlag.VELOCITY_BREACH.name())) {
            velocityScore = Math.min(100, fraudResult.getVelocityCount() * 20.0);
        }

        // Amount component: ramps with magnitude between the threshold and the ceiling
        amountScore = scoreAmount(fraudResult);

        // Location component
        if (fraudResult.isLocationAnomaly()) {
            locationScore = 100;
        }

        double compositeScore = (velocityScore * VELOCITY_WEIGHT)
                + (amountScore * AMOUNT_WEIGHT)
                + (locationScore * LOCATION_WEIGHT);

        // Clamp to 0-100 (all three signals together would otherwise total 110)
        compositeScore = Math.min(100, Math.max(0, compositeScore));

        log.info("Risk score for txn {}: velocity={}, amount={}, location={}, composite={}",
                fraudResult.getTransactionId(), velocityScore, amountScore, locationScore, compositeScore);

        return Math.round(compositeScore * 100.0) / 100.0;
    }

    /**
     * Scores the amount signal on a ramp: 0 at or below the threshold, {@code
     * AMOUNT_RAMP_FLOOR} just above it, rising linearly to {@code AMOUNT_RAMP_CEILING} at
     * the ceiling and flat thereafter.
     *
     * <p>Falls back to the {@code highAmount} boolean when the amount is absent, which is
     * the case for records produced before {@code FraudResult} carried it — during a
     * rolling deploy those must still score rather than throw and land in the DLQ.
     */
    private double scoreAmount(FraudResult fraudResult) {
        BigDecimal amount = fraudResult.getAmount();
        if (amount == null) {
            return fraudResult.isHighAmount() ? AMOUNT_RAMP_CEILING : 0;
        }
        if (amount.compareTo(AmountThresholds.HIGH_AMOUNT_THRESHOLD) <= 0) {
            return 0;
        }
        if (amount.compareTo(AmountThresholds.HIGH_AMOUNT_CEILING) >= 0) {
            return AMOUNT_RAMP_CEILING;
        }

        BigDecimal span = AmountThresholds.HIGH_AMOUNT_CEILING
                .subtract(AmountThresholds.HIGH_AMOUNT_THRESHOLD);
        double progress = amount.subtract(AmountThresholds.HIGH_AMOUNT_THRESHOLD)
                .divide(span, 10, RoundingMode.HALF_UP)
                .doubleValue();

        return AMOUNT_RAMP_FLOOR + (AMOUNT_RAMP_CEILING - AMOUNT_RAMP_FLOOR) * progress;
    }
}
