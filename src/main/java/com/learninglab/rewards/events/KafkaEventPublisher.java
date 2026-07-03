package com.learninglab.rewards.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 WHAT THIS IS — the REAL Kafka producer (active when app.kafka.enabled=true).
 *
 * KafkaTemplate is Spring's helper for sending messages (same idea as
 * JdbcTemplate for SQL or RestTemplate for HTTP). Spring Boot
 * auto-configures it from the spring.kafka.* properties in application.yml —
 * we never new anything up ourselves.
 *
 * THE THREE THINGS EVERY KAFKA SEND HAS:
 *   topic — a named, append-only log ("rewards.redemptions"); like a table
 *           for events. Created automatically here (fine for dev, explicit
 *           in prod).
 *   key   — messages with the SAME key land in the SAME PARTITION, which
 *           guarantees their ORDER. We key by memberId → each member's
 *           events stay in order relative to each other.
 *   value — the payload; our RedemptionEvent record, serialized to JSON
 *           (configured in application.yml).
 *
 * send() is ASYNCHRONOUS — it returns a CompletableFuture immediately and
 * the message goes out in the background. The redemption doesn't wait for
 * Kafka (and doesn't fail if Kafka hiccups — check the whenComplete).
 * ═══════════════════════════════════════════════════════════════════════
 */
@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
public class KafkaEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisher.class);

    private final KafkaTemplate<String, RedemptionEvent> kafkaTemplate;
    private final String topic;

    // Constructor injection (no @Autowired needed on a single constructor).
    // The topic name comes from application.yml via the typed
    // AppKafkaProperties record — config, not code. (The one-value
    // alternative would be @Value("${app.kafka.topic}") String topic;
    // AppKafkaProperties.java explains when to use which.)
    public KafkaEventPublisher(KafkaTemplate<String, RedemptionEvent> kafkaTemplate,
                               AppKafkaProperties kafkaProperties) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = kafkaProperties.topic();
    }

    @Override
    public void publish(RedemptionEvent event) {
        String key = String.valueOf(event.memberId());

        kafkaTemplate.send(topic, key, event).whenComplete((result, ex) -> {
            if (ex != null) {
                // Business already committed — we log, we don't blow up.
                // (Production-grade fix: the "outbox pattern" — see docs/KAFKA.md.)
                log.error("Failed to publish {}", event, ex);
            } else {
                log.info("📤 Published to {} partition {} offset {}: {}",
                        topic,
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset(),
                        event);
            }
        });
    }
}
