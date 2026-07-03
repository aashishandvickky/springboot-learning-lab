package com.learninglab.rewards.web.dto;

import com.learninglab.rewards.domain.Tier;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 📖 WHAT THIS IS — the request body for PUT /api/members/{id}.
 *
 * PUT means "REPLACE the resource with this" — so this record carries
 * EVERY editable field, all required. That's the practical difference from
 * PATCH ("change only the fields I sent", fields optional), and why every
 * field here has a validation annotation: a PUT with a missing name isn't
 * "keep the old name", it's a 400.
 *
 * Compare with CreateMemberRequest (POST): creation doesn't let the client
 * pick a tier (everyone starts SILVER — the controller decides), but an
 * update does. Which fields each verb may touch is a per-endpoint design
 * decision — that's why the two records exist separately instead of being
 * shared.
 */
public record UpdateMemberRequest(
        @NotBlank(message = "name must not be blank")
        String name,

        @NotBlank(message = "email must not be blank")
        @Email(message = "must be a valid email address")
        String email,

        @NotNull(message = "tier is required (SILVER, GOLD or PLATINUM)")
        Tier tier
) {
}
