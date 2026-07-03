package com.learninglab.rewards.domain;

import jakarta.persistence.*;
import java.time.LocalDate;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 BEGINNER'S MAP — Member (a JPA ENTITY)
 *
 * WHAT THIS IS
 * A Java class that Hibernate maps to a database TABLE. One instance = one
 * row. This is the core idea of an ORM (Object-Relational Mapper): you work
 * with Java objects; Hibernate writes the SQL.
 *
 * WHAT'S IN THIS FILE
 * ① @Entity/@Table  — "this class is a table"
 * ② @Id + @GeneratedValue — the primary key and who generates it
 * ③ Columns          — each field becomes a column (@Column customizes it)
 * ④ A protected no-arg constructor — REQUIRED by JPA (Hibernate calls it
 *    via reflection when loading rows from the DB)
 * ⑤ A public constructor + getters/setters — for OUR code to use
 * ⑥ Business methods (earnPoints/spendPoints/updateProfile) — behavior
 *    lives WITH the data it protects; callers use these instead of raw
 *    setters (note there IS no setPoints — that's the point)
 *
 * WHY NO SQL ANYWHERE?
 * Hibernate generates it. Start the app with spring.jpa.show-sql=true
 * (already on in application.yml) and watch the console: every save/find
 * prints the actual SQL it ran. That console IS the lesson.
 * ═══════════════════════════════════════════════════════════════════════
 */
@Entity
// @Table is optional — without it the table is named after the class.
// "member" is a reserved word in MySQL 8, so we name the table explicitly.
@Table(name = "members")
public class Member {

    // ── ② Primary key ──────────────────────────────────────────────────
    // IDENTITY = the database's auto-increment column generates the id.
    // (Oracle background note: Oracle traditionally used SEQUENCE instead;
    //  MySQL uses AUTO_INCREMENT, which maps to IDENTITY.)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // ── ③ Columns ──────────────────────────────────────────────────────
    @Column(nullable = false)
    private String name;

    // unique = true becomes a UNIQUE constraint in the generated schema.
    @Column(nullable = false, unique = true)
    private String email;

    // Enum stored as text ("GOLD"), not a number — see Tier.java for why.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Tier tier = Tier.SILVER;

    @Column(nullable = false)
    private int points;

    private LocalDate joinedOn = LocalDate.now();

    // ── ④ JPA needs this. protected = "for Hibernate, not for you". ────
    protected Member() {
    }

    // ── ⑤ The constructor our own code uses. ───────────────────────────
    public Member(String name, String email, Tier tier, int points) {
        this.name = name;
        this.email = email;
        this.tier = tier;
        this.points = points;
    }

    // ── ⑥ Business behavior — the entity protects its own rules. ───────
    public void earnPoints(int amount) {
        if (amount <= 0) throw new IllegalArgumentException("amount must be positive");
        this.points += amount;
    }

    /** @return true if the member could afford it and points were deducted. */
    public boolean spendPoints(int amount) {
        if (amount > points) return false;
        this.points -= amount;
        return true;
    }

    /**
     * Replace the editable profile fields in one go — what PUT means.
     * Note what is NOT here: points. Clients must never write points
     * directly (imagine PUT {"points": 999999}) — points only move through
     * earnPoints/spendPoints, where the rules live. Deciding which fields
     * an update endpoint may touch IS the design work of a PUT.
     */
    public void updateProfile(String name, String email, Tier tier) {
        this.name = name;
        this.email = email;
        this.tier = tier;
    }

    // Getters (and only the setters that make sense — no setPoints():
    // forcing callers through earn/spend keeps the rules in one place).
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public Tier getTier() { return tier; }
    public int getPoints() { return points; }
    public LocalDate getJoinedOn() { return joinedOn; }

    public void setTier(Tier tier) { this.tier = tier; }
}
