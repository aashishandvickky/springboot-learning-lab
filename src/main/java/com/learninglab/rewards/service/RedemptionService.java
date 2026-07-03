package com.learninglab.rewards.service;

import com.learninglab.rewards.domain.Member;
import com.learninglab.rewards.domain.Redemption;
import com.learninglab.rewards.domain.Reward;
import com.learninglab.rewards.events.EventPublisher;
import com.learninglab.rewards.events.RedemptionEvent;
import com.learninglab.rewards.repository.MemberRepository;
import com.learninglab.rewards.repository.RedemptionRepository;
import com.learninglab.rewards.repository.RewardRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 BEGINNER'S MAP — RedemptionService (the BUSINESS LOGIC layer)
 *
 * WHERE THIS SITS (the classic 3 layers — memorize this picture):
 *   Controller (web/)   — speaks HTTP: parses requests, returns JSON
 *   Service    (HERE)   — speaks BUSINESS: rules, orchestration, transactions
 *   Repository (repository/) — speaks DATABASE: queries via Hibernate
 * (Angular analogy: component → service → HttpClient, same discipline.)
 *
 * THE TWO BIG SPRING IDEAS IN THIS FILE:
 *
 * ① DEPENDENCY INJECTION via the constructor. We never write
 *    `new MemberRepository()` — Spring finds beans (@Service, @Component,
 *    repositories…) at startup, builds the object graph, and hands us our
 *    dependencies. Note the EventPublisher field: it's the INTERFACE —
 *    Spring injects whichever implementation is active (logging or Kafka),
 *    and this class cannot tell the difference. That's the point.
 *
 * ② @Transactional — the redeem() method runs inside ONE database
 *    transaction: deduct points + decrement stock + insert redemption
 *    either ALL happen or NONE do (any exception → automatic rollback).
 *    Try it: redeem with too few points, then check the DB — nothing
 *    changed. Under the hood Spring wraps this class in a PROXY that
 *    opens/commits/rolls back around the method call — which is also why
 *    @Transactional on a private method or a this.method() call silently
 *    does nothing (top interview trap; see docs/JPA_HIBERNATE.md).
 * ═══════════════════════════════════════════════════════════════════════
 */
@Service
public class RedemptionService {

    private static final Logger log = LoggerFactory.getLogger(RedemptionService.class);

    private final MemberRepository memberRepository;
    private final RewardRepository rewardRepository;
    private final RedemptionRepository redemptionRepository;
    private final EventPublisher eventPublisher;

    // ① One constructor → Spring injects all four automatically
    //   (no @Autowired annotation needed since Spring 4.3).
    public RedemptionService(MemberRepository memberRepository,
                             RewardRepository rewardRepository,
                             RedemptionRepository redemptionRepository,
                             EventPublisher eventPublisher) {
        this.memberRepository = memberRepository;
        this.rewardRepository = rewardRepository;
        this.redemptionRepository = redemptionRepository;
        this.eventPublisher = eventPublisher;
    }

    // ② The whole method = one transaction.
    @Transactional
    public Redemption redeem(Long memberId, Long rewardId) {
        // orElseThrow + our own exception → clean 404s at the web layer.
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("Member", memberId));
        Reward reward = rewardRepository.findById(rewardId)
                .orElseThrow(() -> new NotFoundException("Reward", rewardId));

        // Business rules — expressed through the entities' own methods.
        if (!reward.inStock()) {
            throw new BusinessRuleException(reward.getName() + " is out of stock");
        }
        if (!member.spendPoints(reward.getPointsCost())) {
            throw new BusinessRuleException(
                    "%s has %d points but %s costs %d".formatted(
                            member.getName(), member.getPoints(),
                            reward.getName(), reward.getPointsCost()));
        }
        reward.decrementStock();

        // DIRTY CHECKING — a Hibernate superpower: member and reward are
        // "managed" entities inside this transaction. We changed them with
        // plain Java calls and never call save() — Hibernate notices the
        // changes and writes the UPDATEs at commit. Watch the SQL log!
        Redemption redemption = redemptionRepository.save(
                new Redemption(member, reward, reward.getPointsCost()));

        log.info("✅ {} redeemed {} for {} points",
                member.getName(), reward.getName(), reward.getPointsCost());

        // Tell the world. NOTE the subtlety: we're still INSIDE the
        // transaction here — if the commit itself failed afterwards, the
        // event would already be out. Good enough for learning; the real
        // fix is the "outbox pattern" (docs/KAFKA.md, "exactly-once" section).
        eventPublisher.publish(new RedemptionEvent(
                redemption.getId(),
                member.getId(),
                member.getName(),
                reward.getName(),
                redemption.getPointsSpent(),
                redemption.getCreatedAt()));

        return redemption;
    }
}
