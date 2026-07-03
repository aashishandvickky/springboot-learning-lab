package com.learninglab.rewards;

import com.learninglab.rewards.domain.Member;
import com.learninglab.rewards.domain.Redemption;
import com.learninglab.rewards.domain.Reward;
import com.learninglab.rewards.domain.Tier;
import com.learninglab.rewards.repository.MemberRepository;
import com.learninglab.rewards.repository.RewardRepository;
import com.learninglab.rewards.service.BusinessRuleException;
import com.learninglab.rewards.service.RedemptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 WHAT THIS IS — an INTEGRATION test of the whole redemption flow.
 *
 * @SpringBootTest boots the REAL application context: real beans, real
 * Hibernate, real (H2 in-memory) database — no mocks. The test then
 * exercises business behavior exactly the way production code paths do.
 *
 * Notice what we assert: OUTCOMES (points deducted, stock reduced,
 * rollback happened), not implementation details — the same philosophy
 * as React Testing Library on the frontend.
 *
 * Run with:  ./mvnw test
 * ═══════════════════════════════════════════════════════════════════════
 */
@SpringBootTest
class RedemptionFlowTest {

    @Autowired RedemptionService redemptionService;
    @Autowired MemberRepository memberRepository;
    @Autowired RewardRepository rewardRepository;

    @Test
    void successfulRedemption_deductsPoints_decrementsStock_recordsHistory() {
        Member member = memberRepository.save(
                new Member("Test User", "test-happy@example.com", Tier.GOLD, 5000));
        Reward reward = rewardRepository.save(
                new Reward("Test Reward", "Test", 2000, 3));

        Redemption redemption = redemptionService.redeem(member.getId(), reward.getId());

        assertThat(redemption.getId()).isNotNull();
        assertThat(redemption.getPointsSpent()).isEqualTo(2000);
        // Reload from the DB — proves the changes were actually persisted.
        assertThat(memberRepository.findById(member.getId()).orElseThrow().getPoints())
                .isEqualTo(3000);
        assertThat(rewardRepository.findById(reward.getId()).orElseThrow().getStock())
                .isEqualTo(2);
    }

    @Test
    void insufficientPoints_throws_andRollsBackEverything() {
        Member member = memberRepository.save(
                new Member("Poor User", "test-poor@example.com", Tier.SILVER, 100));
        Reward reward = rewardRepository.save(
                new Reward("Pricey Reward", "Test", 9999, 5));

        assertThatThrownBy(() -> redemptionService.redeem(member.getId(), reward.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("costs 9999");

        // THE @Transactional LESSON: the exception rolled the transaction
        // back, so NOTHING changed — points intact, stock intact.
        assertThat(memberRepository.findById(member.getId()).orElseThrow().getPoints())
                .isEqualTo(100);
        assertThat(rewardRepository.findById(reward.getId()).orElseThrow().getStock())
                .isEqualTo(5);
    }
}
