package com.learninglab.rewards.web;

import com.learninglab.rewards.domain.Member;
import com.learninglab.rewards.domain.Tier;
import com.learninglab.rewards.repository.MemberRepository;
import com.learninglab.rewards.repository.RedemptionRepository;
import com.learninglab.rewards.service.NotFoundException;
import com.learninglab.rewards.web.dto.CreateMemberRequest;
import com.learninglab.rewards.web.dto.MemberDto;
import com.learninglab.rewards.web.dto.RedemptionDto;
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
}
