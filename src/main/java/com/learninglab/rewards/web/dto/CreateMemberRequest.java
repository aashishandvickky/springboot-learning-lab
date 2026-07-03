package com.learninglab.rewards.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * 📖 WHAT THIS IS — an INPUT DTO with BEAN VALIDATION.
 *
 * The annotations declare rules; the @Valid annotation on the controller
 * parameter enforces them BEFORE the method body runs. Bad input → Spring
 * throws MethodArgumentNotValidException → GlobalExceptionHandler turns it
 * into a 400 with field-by-field messages. Zero if-statements written.
 *
 * Try it (requests.http): POST a member with an empty name and watch the
 * response list exactly which field failed and why.
 */
public record CreateMemberRequest(
        @NotBlank(message = "name must not be blank")
        String name,

        @NotBlank @Email(message = "must be a valid email address")
        String email
) {
}
