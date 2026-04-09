package com.fraudflux.risk.engine;

import com.fraudflux.common.enums.FraudFlag;
import com.fraudflux.common.event.FraudResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RiskScoringEngineTest {

    /** Amount at or above the ceiling, where the amount signal saturates. */
    private static final BigDecimal SATURATING = new BigDecimal("100000");
    /** Amount just past the HIGH_AMOUNT threshold, at the bottom of the ramp. */
    private static final BigDecimal MARGINAL = new BigDecimal("10001");
    /** Amount below the threshold — flags no amount signal at all. */
    private static final BigDecimal SMALL = new BigDecimal("500");

    private RiskScoringEngine engine;

    @BeforeEach
    void setUp() {
        engine = new RiskScoringEngine();
    }

    @Test
    void shouldReturnZero_WhenNoFlags() {
        FraudResult result = new FraudResult("txn-1", "user-1", List.of(), 1, false, false, SMALL);

        double score = engine.computeRiskScore(result);

        assertEquals(0.0, score);
    }

    @Test
    void shouldScore100_WhenMaxRisk() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.VELOCITY_BREACH.name(), FraudFlag.LOCATION_ANOMALY.name(),
                        FraudFlag.HIGH_AMOUNT.name()),
                10, true, true, SATURATING);

        double score = engine.computeRiskScore(result);

        assertEquals(100.0, score);
    }

    @Test
    void shouldScoreBelowThreshold_WhenOnlyVelocityBreach() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.VELOCITY_BREACH.name()),
                5, false, false, SMALL);

        double score = engine.computeRiskScore(result);

        assertEquals(40.0, score);
    }

    @Test
    void shouldScoreBelowThreshold_WhenOnlyLocationAnomaly() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.LOCATION_ANOMALY.name()),
                1, true, false, SMALL);

        double score = engine.computeRiskScore(result);

        assertEquals(35.0, score);
    }

    @Test
    void shouldScoreBelowThreshold_WhenOnlySaturatingAmount() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.HIGH_AMOUNT.name()),
                1, false, true, SATURATING);

        double score = engine.computeRiskScore(result);

        assertEquals(35.0, score);
    }

    // --- the amount ramp ---------------------------------------------------------------

    @Test
    void shouldScoreNothingForAmount_WhenBelowThreshold() {
        FraudResult result = new FraudResult("txn-1", "user-1", List.of(), 1, false, false,
                new BigDecimal("10000"));

        assertEquals(0.0, engine.computeRiskScore(result),
                "The threshold itself is not a high amount — the flag is raised strictly above it");
    }

    @Test
    void shouldJumpToHalfStrength_WhenAmountBarelyCrossesThreshold() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.HIGH_AMOUNT.name()), 1, false, true, MARGINAL);

        // 50.0 on the ramp, weighted 0.35
        assertEquals(17.5, engine.computeRiskScore(result), 0.01);
    }

    @Test
    void shouldRampWithMagnitude_BetweenThresholdAndCeiling() {
        FraudResult midpoint = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.HIGH_AMOUNT.name()), 1, false, true, new BigDecimal("55000"));

        // Halfway along the ramp → 75.0, weighted 0.35
        assertEquals(26.25, engine.computeRiskScore(midpoint), 0.01);
    }

    @Test
    void shouldSaturate_WhenAmountExceedsCeiling() {
        FraudResult atCeiling = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.HIGH_AMOUNT.name()), 1, false, true, SATURATING);
        FraudResult wayOver = new FraudResult("txn-2", "user-1",
                List.of(FraudFlag.HIGH_AMOUNT.name()), 1, false, true, new BigDecimal("9999999"));

        assertEquals(engine.computeRiskScore(atCeiling), engine.computeRiskScore(wayOver));
    }

    @Test
    void shouldIncreaseMonotonically_AsAmountGrows() {
        double previous = -1;
        for (String amount : List.of("500", "10000", "10001", "25000", "55000", "80000", "100000")) {
            FraudResult result = new FraudResult("txn-1", "user-1",
                    List.of(FraudFlag.HIGH_AMOUNT.name()), 1, false, true, new BigDecimal(amount));
            double score = engine.computeRiskScore(result);
            assertTrue(score >= previous, "Score dropped as the amount grew, at " + amount);
            previous = score;
        }
    }

    // --- the rejection boundary --------------------------------------------------------

    /**
     * A large transfer from a country the user has never transacted from is textbook
     * account takeover: two independent signals must reject even with no velocity burst.
     */
    @Test
    void shouldReject_WhenSaturatingAmountAndLocationAnomaly_WithoutVelocityBreach() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.HIGH_AMOUNT.name(), FraudFlag.LOCATION_ANOMALY.name()),
                1, true, true, SATURATING);

        assertEquals(70.0, engine.computeRiskScore(result));
    }

    /**
     * The flip side of the ramp: a barely-over-threshold amount is weak evidence, so the
     * same pair of flags stays under the bar. This is the behaviour a cliff could not express.
     */
    @Test
    void shouldNotReject_WhenMarginalAmountAndLocationAnomaly() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.HIGH_AMOUNT.name(), FraudFlag.LOCATION_ANOMALY.name()),
                1, true, true, MARGINAL);

        assertEquals(52.5, engine.computeRiskScore(result), 0.01);
    }

    @Test
    void shouldReject_WhenVelocityBreachPairedWithSaturatingAmountOrLocation() {
        FraudResult withAmount = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.VELOCITY_BREACH.name(), FraudFlag.HIGH_AMOUNT.name()),
                5, false, true, SATURATING);
        FraudResult withLocation = new FraudResult("txn-2", "user-1",
                List.of(FraudFlag.VELOCITY_BREACH.name(), FraudFlag.LOCATION_ANOMALY.name()),
                5, true, false, SMALL);

        assertEquals(75.0, engine.computeRiskScore(withAmount));
        assertEquals(75.0, engine.computeRiskScore(withLocation));
    }

    // --- rolling-deploy compatibility ---------------------------------------------------

    /**
     * A FraudResult produced before the amount field existed deserializes with a null
     * amount. It must score off the boolean rather than throw — an NPE here would burn the
     * retry budget and send a legitimate transaction to the DLQ.
     */
    @Test
    void shouldFallBackToBoolean_WhenAmountIsAbsent() {
        FraudResult flagged = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.HIGH_AMOUNT.name()), 1, false, true, null);
        FraudResult unflagged = new FraudResult("txn-2", "user-1",
                List.of(), 1, false, false, null);

        assertEquals(35.0, engine.computeRiskScore(flagged));
        assertEquals(0.0, engine.computeRiskScore(unflagged));
    }
}
