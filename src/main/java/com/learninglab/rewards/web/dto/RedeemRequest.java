package com.learninglab.rewards.web.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 📖 WHAT THIS IS — the body of POST /api/redemptions:
 * {"memberId": 1, "rewardId": 2}. @NotNull rejects missing fields with a
 * clear 400 before any business code runs (see CreateMemberRequest for
 * how validation flows).
 */
public record RedeemRequest(
        @NotNull(message = "memberId is required")
        Long memberId,

        @NotNull(message = "rewardId is required")
        Long rewardId
) {
}
