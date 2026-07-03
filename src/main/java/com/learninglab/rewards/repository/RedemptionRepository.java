package com.learninglab.rewards.repository;

import com.learninglab.rewards.domain.Redemption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/**
 * 📖 WHAT THIS IS — the Redemption repository, home of the N+1 LESSON.
 *
 * Redemption's member/reward are LAZY (see Redemption.java). If you load
 * all redemptions with findAll() and then touch r.getMember().getName()
 * in a loop, Hibernate fires ONE query for the list + ONE PER ROW for
 * each member/reward → the "N+1 problem". With 100 rows: 201 queries.
 *
 * THE FIX: "join fetch" tells Hibernate to load everything in ONE query
 * with JOINs. Try both endpoints in requests.http with show-sql on and
 * literally count the queries in the console:
 *   GET /api/redemptions          → uses findAll()            (N+1! on purpose)
 *   GET /api/redemptions?fast=true→ uses findAllWithDetails() (1 query)
 */
public interface RedemptionRepository extends JpaRepository<Redemption, Long> {

    @Query("""
            select r from Redemption r
            join fetch r.member
            join fetch r.reward
            order by r.createdAt desc
            """)
    List<Redemption> findAllWithDetails();

    List<Redemption> findByMemberIdOrderByCreatedAtDesc(Long memberId);
}
