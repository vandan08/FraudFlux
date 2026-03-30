package com.fraudflux.fraud.engine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VelocityDetectorTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ZSetOperations<String, String> zSetOps;

    private VelocityDetector velocityDetector;

    @BeforeEach
    void setUp() {
        velocityDetector = new VelocityDetector(redisTemplate);
    }

    /** Only the tests that actually touch Redis stub the ZSet operations. */
    private void givenRedisWindowContains(String... transactionIds) {
        when(redisTemplate.opsForZSet()).thenReturn(zSetOps);
        when(zSetOps.rangeByScore(anyString(), anyDouble(), anyDouble()))
                .thenReturn(Set.of(transactionIds));
    }

    @Test
    void shouldReturnCountOfOne_WhenSingleTransaction() {
        String userId = "user-001";
        String txnId = "txn-001";
        Instant now = Instant.now();

        givenRedisWindowContains(txnId);

        int count = velocityDetector.recordAndCount(userId, txnId, now);

        assertEquals(1, count);
        assertFalse(velocityDetector.isVelocityBreach(count));
    }

    @Test
    void shouldDetectVelocityBreach_WhenFiveOrMoreTransactions() {
        String userId = "user-001";
        Instant now = Instant.now();

        givenRedisWindowContains("txn-1", "txn-2", "txn-3", "txn-4", "txn-5");

        int count = velocityDetector.recordAndCount(userId, "txn-5", now);

        assertEquals(5, count);
        assertTrue(velocityDetector.isVelocityBreach(count));
    }

    @Test
    void shouldNotBreach_WhenBelowThreshold() {
        assertFalse(velocityDetector.isVelocityBreach(1));
        assertFalse(velocityDetector.isVelocityBreach(4));
        assertTrue(velocityDetector.isVelocityBreach(5));
        assertTrue(velocityDetector.isVelocityBreach(10));
    }
}
