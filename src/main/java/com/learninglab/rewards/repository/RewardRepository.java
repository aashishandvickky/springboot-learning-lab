package com.learninglab.rewards.repository;

import com.learninglab.rewards.domain.Reward;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 📖 WHAT THIS IS — the Reward table's repository.
 * Nothing new vs MemberRepository (read that one first) — most real
 * repositories look exactly like this: extend JpaRepository, add a couple
 * of derived queries, done.
 */
public interface RewardRepository extends JpaRepository<Reward, Long> {

    // → WHERE category = ?
    List<Reward> findByCategory(String category);

    // → WHERE stock > 0 ORDER BY points_cost ASC
    List<Reward> findByStockGreaterThanOrderByPointsCostAsc(int stock);
}
