package com.learninglab.rewards.domain;

/**
 * 📖 WHAT THIS IS — a plain Java enum used as an entity field.
 *
 * JPA/Hibernate can store enums in a database column. HOW it stores them is
 * controlled by @Enumerated on the field that uses this type (see Member.java):
 *
 *   - EnumType.STRING  → stores "GOLD" (readable, safe when you add values)  ✅
 *   - EnumType.ORDINAL → stores 1 (breaks silently if you reorder the enum) ❌
 *
 * Interview: "always STRING, never ORDINAL" is the expected answer.
 */
public enum Tier {
    SILVER,
    GOLD,
    PLATINUM
}
