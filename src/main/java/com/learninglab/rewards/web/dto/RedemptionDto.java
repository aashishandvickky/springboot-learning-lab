package com.learninglab.rewards.web.dto;

import com.learninglab.rewards.domain.Redemption;

import java.time.Instant;

/**
 * 📖 WHAT THIS IS — the API shape of a Redemption. The interesting bit:
 * it FLATTENS the object graph. The entity holds whole Member/Reward
 * objects; the API exposes just their names. from() touches getMember() /
 * getReward(), so the lazy relations must be loaded — which is exactly
 * what the join-fetch query in RedemptionRepository is for.
 */
public record RedemptionDto(Long id, String memberName, String rewardName,
                            int pointsSpent, String status, Instant createdAt) {

    public static RedemptionDto from(Redemption r) {
        return new RedemptionDto(
                r.getId(),
                r.getMember().getName(),
                r.getReward().getName(),
                r.getPointsSpent(),
                r.getStatus().name(),
                r.getCreatedAt());
    }
}
