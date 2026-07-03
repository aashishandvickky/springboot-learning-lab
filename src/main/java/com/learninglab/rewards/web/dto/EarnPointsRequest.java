package com.learninglab.rewards.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 📖 WHAT THIS IS — the request body for POST /api/members/{id}/points.
 *
 * The endpoint models an ACTION ("this member earned points"), not a
 * resource replacement — which is why it's a POST and deliberately NOT
 * idempotent: send it twice, points are added twice. Contrast with the PUT
 * above it in MemberController (send twice → same end state).
 *
 * Note the double guard on amount: @Min(1) here rejects bad input at the
 * door with a friendly 400, and Member.earnPoints() ALSO refuses ≤ 0 —
 * validation at the boundary plus rules in the domain ("defense in
 * depth"). The entity never trusts that every future caller validated.
 */
public record EarnPointsRequest(
        @NotNull(message = "amount is required")
        @Min(value = 1, message = "amount must be at least 1")
        Integer amount
) {
}
