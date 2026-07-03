package com.learninglab.rewards.events;

import java.time.Instant;

/**
 * 📖 WHAT THIS IS — the MESSAGE we publish to Kafka when a redemption
 * happens. A Java record (immutable, auto equals/hashCode/toString) that
 * gets serialized to JSON on the wire.
 *
 * DESIGN NOTE — events carry PLAIN DATA, never JPA entities:
 * entities drag lazy proxies and DB identity with them; an event is a
 * frozen snapshot of "what happened" that other systems can consume
 * years later. Keep events flat, self-contained, and versionable.
 *
 * On the Kafka topic "rewards.redemptions" this becomes:
 * {"redemptionId":1,"memberId":2,"memberName":"Ashish","rewardName":"…",
 *  "pointsSpent":1200,"occurredAt":"2026-07-04T..."}
 */
public record RedemptionEvent(
        Long redemptionId,
        Long memberId,
        String memberName,
        String rewardName,
        int pointsSpent,
        Instant occurredAt
) {
}
