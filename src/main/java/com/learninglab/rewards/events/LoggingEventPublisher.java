package com.learninglab.rewards.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 📖 WHAT THIS IS — the "no Kafka installed" implementation.
 *
 * @ConditionalOnProperty: this bean only EXISTS when app.kafka.enabled is
 * false (matchIfMissing = true → also when the property isn't set at all).
 * That's why a fresh clone runs with zero infrastructure: events just go
 * to the console log instead of a broker.
 *
 * Watch for its log line when you redeem a reward in Level 1 of the README.
 */
@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "false", matchIfMissing = true)
public class LoggingEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingEventPublisher.class);

    @Override
    public void publish(RedemptionEvent event) {
        log.info("📣 (Kafka disabled — logging instead) Redemption event: {}", event);
    }
}
