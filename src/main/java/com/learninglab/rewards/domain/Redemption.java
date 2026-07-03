package com.learninglab.rewards.domain;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 BEGINNER'S MAP — Redemption ("member X spent points on reward Y")
 *
 * THE NEW IDEA IN THIS FILE: RELATIONSHIPS (@ManyToOne)
 * A redemption row points at one member and one reward — in SQL terms,
 * two FOREIGN KEY columns (member_id, reward_id). In Java terms, the
 * fields are the actual Member/Reward OBJECTS, and Hibernate joins for us.
 *
 * fetch = FetchType.LAZY — THE most important JPA setting to understand:
 *   - LAZY:  loading a Redemption does NOT query the member/reward yet;
 *            Hibernate fetches them only when you call getMember().
 *   - EAGER: every redemption load always joins both tables (often waste).
 * Interview: the "N+1 problem" — load 100 redemptions LAZY, then loop
 * calling getMember() → 1 + 100 queries. Fix: a JOIN FETCH query
 * (see RedemptionRepository.findAllWithDetails()). This repo demonstrates
 * both the problem and the fix.
 * ═══════════════════════════════════════════════════════════════════════
 */
@Entity
@Table(name = "redemptions")
public class Redemption {

    public enum Status { COMPLETED, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Many redemptions → one member. Becomes a member_id FK column.
    // optional = false → NOT NULL constraint + lets Hibernate optimize.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reward_id")
    private Reward reward;

    // We COPY the cost at redemption time. If the reward's price changes
    // next month, history must not change with it. (Classic modeling trap.)
    @Column(nullable = false)
    private int pointsSpent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.COMPLETED;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Redemption() {
    }

    public Redemption(Member member, Reward reward, int pointsSpent) {
        this.member = member;
        this.reward = reward;
        this.pointsSpent = pointsSpent;
    }

    public Long getId() { return id; }
    public Member getMember() { return member; }
    public Reward getReward() { return reward; }
    public int getPointsSpent() { return pointsSpent; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
