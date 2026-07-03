package com.learninglab.rewards.web;

import com.learninglab.rewards.domain.Member;
import com.learninglab.rewards.domain.Tier;
import com.learninglab.rewards.repository.MemberRepository;
import com.learninglab.rewards.repository.RedemptionRepository;
import com.learninglab.rewards.service.NotFoundException;
import com.learninglab.rewards.web.dto.CreateMemberRequest;
import com.learninglab.rewards.web.dto.EarnPointsRequest;
import com.learninglab.rewards.web.dto.MemberDto;
import com.learninglab.rewards.web.dto.RedemptionDto;
import com.learninglab.rewards.web.dto.UpdateMemberRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 BEGINNER'S MAP — MemberController (the WEB layer / REST API)
 *
 * WHAT A CONTROLLER IS
 * The HTTP front door. Annotations map URLs + verbs to methods; Spring
 * handles everything else (routing, JSON in/out via Jackson, status
 * codes). Return a DTO → it becomes a JSON response automatically.
 *
 * THE ENDPOINTS THIS FILE DEFINES (try each in requests.http):
 * ① GET  /api/members               → list all (optional ?tier=GOLD filter)
 * ② GET  /api/members/{id}          → one member, or 404
 * ③ GET  /api/members/{id}/redemptions → a member's history
 * ④ POST /api/members               → create (validated!), returns 201
 * ⑤ PUT  /api/members/{id}          → replace the profile, returns 200
 * ⑥ POST /api/members/{id}/points   → earn points (an ACTION), returns 200
 *
 * ⑤ vs ⑥ is the POST-vs-PUT interview answer, live:
 *   PUT  = "make the resource look exactly like this" → IDEMPOTENT
 *          (send it 5 times, the row ends up identical — safe to retry)
 *   POST = "do this thing once" → NOT idempotent
 *          (send it 5 times, points are added 5 times)
 * Prove it yourself: requests.http has both, with a repeat-me experiment.
 *
 * THE ANNOTATION VOCABULARY (same on every controller you'll ever read):
 *   @RestController = @Controller + "return values are the response body"
 *   @RequestMapping = URL prefix for the whole class
 *   @GetMapping/@PostMapping = HTTP verb + path for one method
 *   @PathVariable  = a piece of the URL     (/members/42        → id=42)
 *   @RequestParam  = a query parameter      (?tier=GOLD         → tier)
 *   @RequestBody   = the JSON request body, parsed into a Java object
 *   @Valid         = run bean validation on that object first
 *
 * KEEPING IT THIN: simple reads call repositories directly; anything with
 * BUSINESS RULES goes through a service (see RedemptionController). A
 * controller should never contain an if-statement about points or stock.
 * ═══════════════════════════════════════════════════════════════════════
 */
@RestController
@RequestMapping("/api/members")
public class MemberController {

    private final MemberRepository memberRepository;
    private final RedemptionRepository redemptionRepository;

    public MemberController(MemberRepository memberRepository,
                            RedemptionRepository redemptionRepository) {
        this.memberRepository = memberRepository;
        this.redemptionRepository = redemptionRepository;
    }

    // ── ① GET /api/members?tier=GOLD (tier optional) ────────────────────
    @GetMapping
    public List<MemberDto> all(@RequestParam(required = false) Tier tier) {
        List<Member> members = (tier == null)
                ? memberRepository.findAll()
                : memberRepository.findByTierOrderByPointsDesc(tier);
        // Entities → DTOs. .stream().map() is the Java equivalent of JS .map().
        return members.stream().map(MemberDto::from).toList();
    }

    // ── ② GET /api/members/42 ───────────────────────────────────────────
    @GetMapping("/{id}")
    public MemberDto one(@PathVariable Long id) {
        return memberRepository.findById(id)
                .map(MemberDto::from)
                .orElseThrow(() -> new NotFoundException("Member", id));
    }

    // ── ③ GET /api/members/42/redemptions ───────────────────────────────
    @GetMapping("/{id}/redemptions")
    public List<RedemptionDto> redemptions(@PathVariable Long id) {
        if (!memberRepository.existsById(id)) {
            throw new NotFoundException("Member", id);
        }
        return redemptionRepository.findByMemberIdOrderByCreatedAtDesc(id)
                .stream().map(RedemptionDto::from).toList();
    }

    // ── ④ POST /api/members  {"name":"…","email":"…"} ────────────────────
    // 201 Created is the correct status for "something new now exists".
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MemberDto create(@Valid @RequestBody CreateMemberRequest request) {
        Member saved = memberRepository.save(
                new Member(request.name(), request.email(), Tier.SILVER, 0));
        return MemberDto.from(saved);
    }

    // ── ⑤ PUT /api/members/42  {"name":"…","email":"…","tier":"GOLD"} ────
    // The load-modify-save shape of every update: fetch the row as an
    // entity (or 404), let the entity apply the change, save. Status is
    // 200 (the resource exists and here's its new state) — 201 is only for
    // creation. Watch the console: a SELECT then an UPDATE.
    @PutMapping("/{id}")
    public MemberDto update(@PathVariable Long id,
                            @Valid @RequestBody UpdateMemberRequest request) {
        Member member = memberRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Member", id));
        member.updateProfile(request.name(), request.email(), request.tier());
        return MemberDto.from(memberRepository.save(member));
    }

    // ── ⑥ POST /api/members/42/points  {"amount":500} ────────────────────
    // Why POST on a sub-path and not PUT on the member? Because "earn 500
    // points" is an EVENT to apply, not a state to store. Modeling actions
    // as POSTs to sub-resources (…/points, …/activate) is the standard REST
    // pattern for things that aren't simple field edits.
    @PostMapping("/{id}/points")
    public MemberDto earnPoints(@PathVariable Long id,
                                @Valid @RequestBody EarnPointsRequest request) {
        Member member = memberRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Member", id));
        member.earnPoints(request.amount());   // the rule lives in the entity
        return MemberDto.from(memberRepository.save(member));
    }
}
