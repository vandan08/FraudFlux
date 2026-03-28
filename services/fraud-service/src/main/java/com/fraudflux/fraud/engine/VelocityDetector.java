package com.fraudflux.fraud.engine;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Set;

/**
 * Sliding Window Velocity Detector using Redis Sorted Sets.
 *
 * Tracks transaction timestamps per user in a 10-second window.
 * Key: user:{userId}:transactions
 * Score: epoch milliseconds
 * Member: transactionId
 *
 * If a user has 5+ transactions in a 10-second window, it flags VELOCITY_BREACH.
 */
@Component
public class VelocityDetector {

    private static final Logger log = LoggerFactory.getLogger(VelocityDetector.class);
    private static final long WINDOW_SECONDS = 10;
    private static final int VELOCITY_THRESHOLD = 5;

    private final StringRedisTemplate redisTemplate;

    public VelocityDetector(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Records a transaction and returns the count of transactions in the sliding window.
     */
    public int recordAndCount(String userId, String transactionId, Instant timestamp) {
        String key = "user:" + userId + ":transactions";
        long nowMs = timestamp.toEpochMilli();
        long windowStartMs = nowMs - (WINDOW_SECONDS * 1000);

        // Remove entries older than the sliding window
        redisTemplate.opsForZSet().removeRangeByScore(key, 0, windowStartMs);

        // Add the current transaction
        redisTemplate.opsForZSet().add(key, transactionId, nowMs);

        // Set TTL on the key to auto-expire (window + buffer)
        redisTemplate.expire(key, java.time.Duration.ofSeconds(WINDOW_SECONDS * 2));

        // Count transactions in the window
        Set<String> txnsInWindow = redisTemplate.opsForZSet().rangeByScore(key, windowStartMs, nowMs);
        int count = txnsInWindow != null ? txnsInWindow.size() : 0;

        log.info("Velocity check for user {}: {} transactions in {}s window (threshold: {})",
                userId, count, WINDOW_SECONDS, VELOCITY_THRESHOLD);

        return count;
    }

    public boolean isVelocityBreach(int count) {
        return count >= VELOCITY_THRESHOLD;
    }
}
