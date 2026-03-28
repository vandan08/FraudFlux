package com.fraudflux.fraud.engine;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Behavior Drift Detector — detects sudden location changes for a user.
 *
 * Stores the last known location per user in Redis:
 *   Key: user:{userId}:lastLocation
 *   Value: location string (e.g., "India", "US")
 *
 * If the new transaction location differs from stored location, it flags LOCATION_ANOMALY.
 */
@Component
public class BehaviorDriftDetector {

    private static final Logger log = LoggerFactory.getLogger(BehaviorDriftDetector.class);
    private static final Duration LOCATION_TTL = Duration.ofHours(24);

    private final StringRedisTemplate redisTemplate;

    public BehaviorDriftDetector(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Checks if the user's location has suddenly changed.
     * Returns true if there is a location anomaly (drift detected).
     */
    public boolean detectDrift(String userId, String currentLocation) {
        String key = "user:" + userId + ":lastLocation";
        String lastLocation = redisTemplate.opsForValue().get(key);

        boolean anomaly = false;

        if (lastLocation != null && !lastLocation.equalsIgnoreCase(currentLocation)) {
            log.warn("LOCATION ANOMALY for user {}: {} → {}", userId, lastLocation, currentLocation);
            anomaly = true;
        }

        // Update last location
        redisTemplate.opsForValue().set(key, currentLocation, LOCATION_TTL);

        return anomaly;
    }
}
