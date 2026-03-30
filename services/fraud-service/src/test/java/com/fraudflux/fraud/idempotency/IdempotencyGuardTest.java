package com.fraudflux.fraud.idempotency;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IdempotencyGuardTest {

    private static final String TXN_ID = "txn-001";
    private static final String KEY = "fraud:processed:" + TXN_ID;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    private IdempotencyGuard guard;

    @BeforeEach
    void setUp() {
        guard = new IdempotencyGuard(redisTemplate);
    }

    private void givenSetIfAbsentReturns(Boolean result) {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(eq(KEY), anyString(), any(Duration.class))).thenReturn(result);
    }

    @Test
    void shouldClaim_WhenTransactionSeenForTheFirstTime() {
        givenSetIfAbsentReturns(true);

        assertTrue(guard.claim(TXN_ID));
    }

    @Test
    void shouldRejectClaim_WhenTransactionAlreadyProcessed() {
        givenSetIfAbsentReturns(false);

        assertFalse(guard.claim(TXN_ID));
    }

    @Test
    void shouldRejectClaim_WhenRedisReturnsNull() {
        givenSetIfAbsentReturns(null);

        assertFalse(guard.claim(TXN_ID), "a null reply must not be treated as a won claim");
    }

    @Test
    void shouldDeleteKey_OnRelease() {
        guard.release(TXN_ID);

        verify(redisTemplate).delete(KEY);
    }
}
