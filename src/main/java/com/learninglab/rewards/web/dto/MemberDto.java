package com.learninglab.rewards.web.dto;

import com.learninglab.rewards.domain.Member;
import com.learninglab.rewards.domain.Tier;

import java.time.LocalDate;

/**
 * 📖 WHAT THIS IS — a DTO (Data Transfer Object): the JSON SHAPE the API
 * exposes, kept separate from the JPA entity.
 *
 * WHY NOT RETURN THE ENTITY DIRECTLY? Three real reasons:
 *  1. Lazy relations blow up or trigger surprise queries during JSON
 *     serialization (the classic LazyInitializationException).
 *  2. The API contract shouldn't change every time the DB schema does.
 *  3. You control exactly what leaks out (no internal fields/versions).
 *
 * A record + a static from() mapper is the lightweight standard.
 * (Big projects use MapStruct to generate these mappers.)
 */
public record MemberDto(Long id, String name, String email, Tier tier,
                        int points, LocalDate joinedOn) {

    public static MemberDto from(Member m) {
        return new MemberDto(m.getId(), m.getName(), m.getEmail(),
                m.getTier(), m.getPoints(), m.getJoinedOn());
    }
}
