package com.learninglab.rewards.repository;

import com.learninglab.rewards.domain.Member;
import com.learninglab.rewards.domain.Tier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 📖 WHAT THIS IS — a SLICE test (@DataJpaTest): boots ONLY the JPA layer
 * (entities + repositories + an in-memory DB) — no web server, no Kafka,
 * no services. Much faster than @SpringBootTest; use it to verify that
 * queries do what their names promise.
 *
 * Bonus behavior: each test runs in a transaction that is ROLLED BACK at
 * the end, so tests can't pollute each other's data.
 */
@DataJpaTest
class MemberRepositoryTest {

    @Autowired MemberRepository memberRepository;

    @Test
    void findByEmail_findsTheRightMember() {
        memberRepository.save(new Member("Alice", "alice@example.com", Tier.GOLD, 1000));

        var found = memberRepository.findByEmail("alice@example.com");

        assertThat(found).isPresent();
        assertThat(found.orElseThrow().getName()).isEqualTo("Alice");
        assertThat(memberRepository.findByEmail("nobody@example.com")).isEmpty();
    }

    @Test
    void findBigSpenders_filtersAndOrdersByPoints() {
        memberRepository.save(new Member("Low", "low@example.com", Tier.SILVER, 100));
        memberRepository.save(new Member("Mid", "mid@example.com", Tier.GOLD, 3000));
        memberRepository.save(new Member("High", "high@example.com", Tier.PLATINUM, 9000));

        var bigSpenders = memberRepository.findBigSpenders(1000);

        assertThat(bigSpenders)
                .extracting(Member::getName)
                .containsExactly("High", "Mid"); // ordered points desc, Low excluded
    }
}
