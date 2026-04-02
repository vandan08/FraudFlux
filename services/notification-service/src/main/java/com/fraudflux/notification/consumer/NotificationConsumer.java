package com.fraudflux.notification.consumer;

import com.fraudflux.common.constants.KafkaTopics;
import com.fraudflux.common.event.DecisionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

/**
 * Notification consumer that logs final transaction decisions.
 * In production, this would send emails, SMS, push notifications, etc.
 */
@Service
public class NotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationConsumer.class);

    @KafkaListener(
            topics = KafkaTopics.DECISION_RESULTS,
            groupId = "notification-service-group",
            containerFactory = "decisionResultListenerFactory"
    )
    public void consume(DecisionResult decision) {
        log.info("═══════════════════════════════════════════════════════════");
        log.info("📧 NOTIFICATION for Transaction: {}", decision.getTransactionId());
        log.info("   User:      {}", decision.getUserId());
        log.info("   Status:    {}", decision.getStatus());
        log.info("   RiskScore: {}", decision.getRiskScore());
        log.info("   Flags:     {}", decision.getFraudFlags());
        log.info("   Reason:    {}", decision.getReason());
        log.info("═══════════════════════════════════════════════════════════");

        // In production: send email, SMS, push notification, webhook, etc.
    }
}
