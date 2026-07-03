package com.learninglab.rewards.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 WHAT THIS IS — the Kafka CONSUMER side, in the same app for learning.
 *
 * In real systems the consumer is usually a DIFFERENT service (analytics,
 * email, fraud detection) — that decoupling is Kafka's whole point: the
 * producer doesn't know or care who listens. We keep it in-process here so
 * you can watch both ends in one console.
 *
 * @KafkaListener does the heavy lifting: Spring starts a background
 * container that polls the topic and calls this method for each message,
 * already deserialized from JSON back into a RedemptionEvent.
 *
 * groupId — consumers with the same group SHARE the work (each message
 * goes to ONE of them); a DIFFERENT group gets ITS OWN full copy of every
 * message. Scale-out and fan-out, one concept. See docs/KAFKA.md.
 *
 * WHAT IT DOES: keeps live in-memory stats you can query at
 * GET /api/stats — proof the message really made the round trip
 * service → Kafka → listener. Restart the app and watch the stats rebuild
 * from... nothing (in-memory!). Exercise: why does auto-offset-reset
 * matter here? (docs/EXERCISES.md)
 * ═══════════════════════════════════════════════════════════════════════
 */
@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
public class RedemptionEventListener {

    private static final Logger log = LoggerFactory.getLogger(RedemptionEventListener.class);

    private final AtomicInteger totalRedemptions = new AtomicInteger();
    private final AtomicLong totalPointsSpent = new AtomicLong();
    private final Map<String, AtomicInteger> redemptionsByReward = new ConcurrentHashMap<>();

    @KafkaListener(topics = "${app.kafka.topic}", groupId = "rewards-analytics")
    public void onRedemption(RedemptionEvent event) {
        log.info("📥 Consumed from Kafka: {}", event);

        totalRedemptions.incrementAndGet();
        totalPointsSpent.addAndGet(event.pointsSpent());
        redemptionsByReward
                .computeIfAbsent(event.rewardName(), k -> new AtomicInteger())
                .incrementAndGet();
    }

    /** Snapshot for the /api/stats endpoint. */
    public Map<String, Object> snapshot() {
        return Map.of(
                "totalRedemptions", totalRedemptions.get(),
                "totalPointsSpent", totalPointsSpent.get(),
                "redemptionsByReward", Map.copyOf(
                        redemptionsByReward.entrySet().stream()
                                .collect(java.util.stream.Collectors.toMap(
                                        Map.Entry::getKey, e -> e.getValue().get()))));
    }
}
