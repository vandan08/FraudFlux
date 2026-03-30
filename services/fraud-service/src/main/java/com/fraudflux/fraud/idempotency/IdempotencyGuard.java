package com.fraudflux.fraud.idempotency;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * At-least-once delivery means the same transaction can reach this service more
 * than once: a rebalance, a redelivery after an error, or a duplicate produce.
 * Re-running the analysis would double-count the transaction in the velocity
 * window and manufacture a fraud signal that never happened.
 *
 * The guard claims a transactionId in Redis with SETNX + TTL. The claim is
 * released if processing throws, so genuine retries still work — only
 * *successfully processed* transactions are suppressed.
 */
@Component
public class IdempotencyGuard {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyGuard.class);
    private static final String KEY_PREFIX = "fraud:processed:";

    /** Long enough to cover redelivery and consumer restarts, short enough to bound memory. */
    private static final Duration CLAIM_TTL = Duration.ofHours(1);

    private final StringRedisTemplate redisTemplate;

    public IdempotencyGuard(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * @return true if this call won the claim and should process the transaction;
     *         false if another delivery already processed it.
     */
    public boolean claim(String transactionId) {
        Boolean claimed = redisTemplate.opsForValue()
                .setIfAbsent(key(transactionId), Instant.now().toString(), CLAIM_TTL);
        boolean won = Boolean.TRUE.equals(claimed);
        if (!won) {
            log.info("Duplicate delivery for txn {} — already processed, skipping", transactionId);
        }
        return won;
    }

    /** Releases a claim so the record can be retried or deliberately replayed. */
    public void release(String transactionId) {
        redisTemplate.delete(key(transactionId));
    }

    private String key(String transactionId) {
        return KEY_PREFIX + transactionId;
    }
}
