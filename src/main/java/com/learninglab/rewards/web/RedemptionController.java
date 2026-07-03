package com.learninglab.rewards.web;

import com.learninglab.rewards.repository.RedemptionRepository;
import com.learninglab.rewards.service.RedemptionService;
import com.learninglab.rewards.web.dto.RedeemRequest;
import com.learninglab.rewards.web.dto.RedemptionDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 BEGINNER'S MAP — RedemptionController (where the action happens)
 *
 * ① POST /api/redemptions {"memberId":1,"rewardId":2}
 *    THE endpoint of this whole lab. Follow the request with a debugger or
 *    the logs: controller → RedemptionService.redeem() [one transaction:
 *    points deducted, stock decremented, row inserted] → event published
 *    (log line or Kafka depending on profile) → 201 + JSON. Every layer of
 *    the app participates in this one call.
 *
 * ② GET /api/redemptions          → deliberately does N+1 queries
 * ③ GET /api/redemptions?fast=true → same data, ONE query (join fetch)
 *    Run both with the SQL log visible and count the selects — the most
 *    valuable performance lesson in JPA, live on your machine.
 * ═══════════════════════════════════════════════════════════════════════
 */
@RestController
@RequestMapping("/api/redemptions")
public class RedemptionController {

    private final RedemptionService redemptionService;
    private final RedemptionRepository redemptionRepository;

    public RedemptionController(RedemptionService redemptionService,
                                RedemptionRepository redemptionRepository) {
        this.redemptionService = redemptionService;
        this.redemptionRepository = redemptionRepository;
    }

    // ── ① The big one ───────────────────────────────────────────────────
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RedemptionDto redeem(@Valid @RequestBody RedeemRequest request) {
        return RedemptionDto.from(
                redemptionService.redeem(request.memberId(), request.rewardId()));
    }

    // ── ②/③ The N+1 demo ────────────────────────────────────────────────
    // readOnly transaction: keeps the Hibernate session open while the
    // DTO mapper touches lazy member/reward fields (slow path), and hints
    // the DB/Hibernate that nothing will be written.
    @GetMapping
    @Transactional(readOnly = true)
    public List<RedemptionDto> all(@RequestParam(defaultValue = "false") boolean fast) {
        var redemptions = fast
                ? redemptionRepository.findAllWithDetails() // 1 query (join fetch)
                : redemptionRepository.findAll();           // 1 + N + N queries!
        return redemptions.stream().map(RedemptionDto::from).toList();
    }
}
