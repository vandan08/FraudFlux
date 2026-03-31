package com.fraudflux.risk.engine;

import com.fraudflux.common.enums.FraudFlag;
import com.fraudflux.common.event.FraudResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RiskScoringEngineTest {

    private RiskScoringEngine engine;

    @BeforeEach
    void setUp() {
        engine = new RiskScoringEngine();
    }

    @Test
    void shouldReturnZero_WhenNoFlags() {
        FraudResult result = new FraudResult("txn-1", "user-1", List.of(), 1, false, false);

        double score = engine.computeRiskScore(result);

        assertEquals(0.0, score);
    }

    @Test
    void shouldScoreHigh_WhenAllFlagsPresent() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.VELOCITY_BREACH.name(), FraudFlag.LOCATION_ANOMALY.name(),
                        FraudFlag.HIGH_AMOUNT.name()),
                5, true, true);

        double score = engine.computeRiskScore(result);

        assertTrue(score >= 70, "Score should be >= 70 for all flags, got: " + score);
    }

    @Test
    void shouldScoreModerate_WhenOnlyVelocityBreach() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.VELOCITY_BREACH.name()),
                5, false, false);

        double score = engine.computeRiskScore(result);

        assertTrue(score > 0 && score < 70, "Score should be moderate, got: " + score);
    }

    @Test
    void shouldScore100_WhenMaxRisk() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.VELOCITY_BREACH.name(), FraudFlag.LOCATION_ANOMALY.name(),
                        FraudFlag.HIGH_AMOUNT.name()),
                10, true, true);

        double score = engine.computeRiskScore(result);

        assertEquals(100.0, score);
    }

    @Test
    void shouldScore30_WhenOnlyHighAmount() {
        FraudResult result = new FraudResult("txn-1", "user-1",
                List.of(FraudFlag.HIGH_AMOUNT.name()),
                1, false, true);

        double score = engine.computeRiskScore(result);

        assertEquals(30.0, score);
    }
}
