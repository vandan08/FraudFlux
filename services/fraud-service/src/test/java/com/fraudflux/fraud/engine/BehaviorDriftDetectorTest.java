package com.fraudflux.fraud.engine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BehaviorDriftDetectorTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    private BehaviorDriftDetector detector;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        detector = new BehaviorDriftDetector(redisTemplate);
    }

    @Test
    void shouldNotDetectDrift_FirstTransaction() {
        when(valueOps.get("user:user-001:lastLocation")).thenReturn(null);

        boolean drift = detector.detectDrift("user-001", "India");

        assertFalse(drift);
        verify(valueOps).set(eq("user:user-001:lastLocation"), eq("India"), any());
    }

    @Test
    void shouldNotDetectDrift_SameLocation() {
        when(valueOps.get("user:user-001:lastLocation")).thenReturn("India");

        boolean drift = detector.detectDrift("user-001", "India");

        assertFalse(drift);
    }

    @Test
    void shouldDetectDrift_DifferentLocation() {
        when(valueOps.get("user:user-001:lastLocation")).thenReturn("India");

        boolean drift = detector.detectDrift("user-001", "US");

        assertTrue(drift);
    }

    @Test
    void shouldDetectDrift_CaseInsensitive() {
        when(valueOps.get("user:user-001:lastLocation")).thenReturn("india");

        boolean drift = detector.detectDrift("user-001", "India");

        assertFalse(drift);
    }
}
