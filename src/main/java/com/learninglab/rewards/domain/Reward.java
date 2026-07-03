package com.learninglab.rewards.domain;

import jakarta.persistence.*;

/**
 * 📖 WHAT THIS IS — the catalog item members spend points on.
 * A second, simpler @Entity. Read Member.java first for the full anatomy;
 * this file only adds one new idea:
 *
 * @Version — OPTIMISTIC LOCKING. Hibernate adds a hidden "version" column.
 * Every UPDATE runs as:  ... SET stock=?, version=version+1 WHERE id=? AND version=?
 * If two requests try to buy the last item at the same time, the second
 * UPDATE matches 0 rows and Hibernate throws OptimisticLockException
 * instead of silently overselling. No SELECT ... FOR UPDATE needed.
 * Interview: optimistic (version check, no locks held) vs pessimistic
 * (SELECT FOR UPDATE, locks held) — know both, default to optimistic.
 */
@Entity
@Table(name = "rewards")
public class Reward {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String category;

    @Column(nullable = false)
    private int pointsCost;

    @Column(nullable = false)
    private int stock;

    @Version
    private Long version;

    protected Reward() {
    }

    public Reward(String name, String category, int pointsCost, int stock) {
        this.name = name;
        this.category = category;
        this.pointsCost = pointsCost;
        this.stock = stock;
    }

    public boolean inStock() {
        return stock > 0;
    }

    public void decrementStock() {
        if (stock <= 0) throw new IllegalStateException("out of stock");
        this.stock--;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public int getPointsCost() { return pointsCost; }
    public int getStock() { return stock; }
}
