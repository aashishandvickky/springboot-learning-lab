package com.learninglab.rewards.web.dto;

import com.learninglab.rewards.domain.Reward;

/**
 * 📖 WHAT THIS IS — the API shape of a Reward. See MemberDto for why DTOs
 * exist. Note what's deliberately MISSING: the @Version field — internal
 * plumbing that callers have no business seeing.
 */
public record RewardDto(Long id, String name, String category, int pointsCost, int stock) {

    public static RewardDto from(Reward r) {
        return new RewardDto(r.getId(), r.getName(), r.getCategory(),
                r.getPointsCost(), r.getStock());
    }
}
