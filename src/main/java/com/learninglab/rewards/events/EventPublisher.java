package com.learninglab.rewards.events;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 WHAT THIS IS — a seam between our business logic and Kafka.
 *
 * The service layer depends on THIS INTERFACE, never on Kafka directly.
 * Two implementations exist, and Spring picks one at startup based on
 * the app.kafka.enabled property (this is DI + conditional beans — one
 * of Spring's superpowers):
 *
 *   app.kafka.enabled=false → LoggingEventPublisher (just logs; default,
 *                             so the app runs with NOTHING installed)
 *   app.kafka.enabled=true  → KafkaEventPublisher   (real Kafka; used by
 *                             the mysql/docker profiles)
 *
 * WHY THIS MATTERS BEYOND THIS REPO: swap "Kafka" for any external system
 * (mail, SMS, payment gateway) — the pattern of "interface + conditional
 * implementations" is how Spring apps stay testable and runnable locally.
 * Angular analogy: providing a different service implementation per
 * environment via an InjectionToken.
 * ═══════════════════════════════════════════════════════════════════════
 */
public interface EventPublisher {

    void publish(RedemptionEvent event);
}
