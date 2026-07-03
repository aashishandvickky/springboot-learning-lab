package com.learninglab.rewards.events;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 WHAT THIS IS — the app.kafka.* settings as ONE TYPED OBJECT
 *                   (@ConfigurationProperties — the grown-up @Value)
 *
 * Two ways to read your own config in Spring, both used in this repo on
 * the SAME properties so you can compare (a classic interview contrast):
 *
 *   @Value("${app.kafka.topic}")       one string, injected where needed.
 *                                      Fine for a single value; gets messy
 *                                      when a feature has several.
 *
 *   @ConfigurationProperties("app.kafka")  ← this class. Binds the whole
 *   app.kafka.* subtree onto a record ONCE: typed (enabled is a real
 *   boolean), grouped, IDE-autocompletable, and testable as a plain
 *   object. This is the standard for any config with 2+ related values.
 *
 * A record works because Boot binds via the constructor — immutable
 * config, no setters. Discovery: @ConfigurationPropertiesScan on
 * RewardsServiceApplication is what makes Boot notice this class.
 *
 * SUBTLE BUT INTERVIEW-WORTHY — two places still use the RAW property
 * string instead of this bean, because annotations are evaluated where
 * beans can't go:
 *   • @ConditionalOnProperty("app.kafka.enabled") on both publishers —
 *     conditions run while the container is still DECIDING which beans to
 *     create, before any properties bean exists.
 *   • @KafkaListener(topics = "${app.kafka.topic}") — annotation
 *     attributes must be compile-time constants + placeholders.
 * ═══════════════════════════════════════════════════════════════════════
 *
 * @param enabled real Kafka (true) or the logging fallback (false)?
 * @param topic   the topic redemption events are published to
 */
@ConfigurationProperties(prefix = "app.kafka")
public record AppKafkaProperties(boolean enabled, String topic) {
}
