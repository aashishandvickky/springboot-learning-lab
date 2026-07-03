package com.learninglab.rewards.config;

import com.learninglab.rewards.domain.Member;
import com.learninglab.rewards.domain.Reward;
import com.learninglab.rewards.domain.Tier;
import com.learninglab.rewards.repository.MemberRepository;
import com.learninglab.rewards.repository.RewardRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 📖 WHAT THIS IS — demo data, loaded at startup.
 *
 * CommandLineRunner = "run this after the application has fully started".
 * Spring sees a bean implementing it and calls run() once. We seed only
 * when the DB is empty, so restarts against MySQL don't duplicate rows
 * (H2 in-memory starts empty every time, so it always seeds there).
 *
 * Alternatives you'll meet in real projects: data.sql scripts, and
 * Flyway/Liquibase migrations — see docs/JPA_HIBERNATE.md ("schema
 * management") for when each is appropriate.
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final MemberRepository memberRepository;
    private final RewardRepository rewardRepository;

    public DataSeeder(MemberRepository memberRepository, RewardRepository rewardRepository) {
        this.memberRepository = memberRepository;
        this.rewardRepository = rewardRepository;
    }

    @Override
    public void run(String... args) {
        if (memberRepository.count() > 0) {
            log.info("Database already has data — skipping seed");
            return;
        }

        memberRepository.saveAll(List.of(
                new Member("Ashish Sharma", "ashish@example.com", Tier.GOLD, 5000),
                new Member("Priya Patel", "priya@example.com", Tier.PLATINUM, 12000),
                new Member("Rahul Verma", "rahul@example.com", Tier.SILVER, 800),
                new Member("Sneha Iyer", "sneha@example.com", Tier.GOLD, 4200)));

        rewardRepository.saveAll(List.of(
                new Reward("Wireless Earbuds", "Electronics", 3500, 10),
                new Reward("Smart Watch", "Electronics", 8000, 5),
                new Reward("Coffee Maker", "Home", 2500, 8),
                new Reward("Air Fryer", "Home", 4000, 6),
                new Reward("Yoga Mat", "Fitness", 900, 20),
                new Reward("Resistance Bands", "Fitness", 600, 2)));

        log.info("🌱 Seeded {} members and {} rewards",
                memberRepository.count(), rewardRepository.count());
    }
}
