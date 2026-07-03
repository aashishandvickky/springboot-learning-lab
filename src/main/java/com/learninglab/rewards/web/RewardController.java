package com.learninglab.rewards.web;

import com.learninglab.rewards.repository.RewardRepository;
import com.learninglab.rewards.service.NotFoundException;
import com.learninglab.rewards.web.dto.RewardDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 📖 WHAT THIS IS — the reward catalog API. Read MemberController first
 * for the annotation vocabulary; almost nothing new here, which is itself
 * the lesson: once you can read one Spring controller, you can read them all.
 *
 *   GET /api/rewards                → the catalog
 *   GET /api/rewards?category=Home  → filtered
 *   GET /api/rewards/{id}           → one reward, or 404
 *   GET /api/rewards/paged          → the catalog, PAGINATED (see below)
 *
 * THE ONE NEW IDEA — PAGINATION (an interview favorite):
 * Never return an unbounded list from a real API — "the catalog" might be
 * 100,000 rows. Spring Data solves this end to end with two types:
 *   Pageable — the REQUEST side: which page, how big, sorted how. Spring
 *              builds it automatically from ?page=&size=&sort= parameters.
 *   Page<T>  — the RESPONSE side: one slice of results PLUS the metadata
 *              a UI needs to render pager buttons (totalElements,
 *              totalPages, current page number).
 * Watch the console when you call it: Hibernate runs the query with
 * LIMIT/OFFSET *and* a second count(*) query — that count is where
 * totalElements comes from. Interview: "how do you paginate with Spring
 * Data?" → repository method takes Pageable, returns Page; deep pages get
 * slow because OFFSET still scans skipped rows (keyset pagination is the
 * advanced fix).
 */
@RestController
@RequestMapping("/api/rewards")
public class RewardController {

    private final RewardRepository rewardRepository;

    public RewardController(RewardRepository rewardRepository) {
        this.rewardRepository = rewardRepository;
    }

    @GetMapping
    public List<RewardDto> all(@RequestParam(required = false) String category) {
        var rewards = (category == null)
                ? rewardRepository.findAll()
                : rewardRepository.findByCategory(category);
        return rewards.stream().map(RewardDto::from).toList();
    }

    @GetMapping("/{id}")
    public RewardDto one(@PathVariable Long id) {
        return rewardRepository.findById(id)
                .map(RewardDto::from)
                .orElseThrow(() -> new NotFoundException("Reward", id));
    }

    // ── GET /api/rewards/paged?page=0&size=3&sort=pointsCost,desc ───────
    // Pageable arrives pre-built from the query parameters; @PageableDefault
    // is what you get when the caller sends none. NOTE: sort names are
    // ENTITY FIELDS ("pointsCost"), not column names ("points_cost") —
    // this is the JPA layer, not SQL.
    @GetMapping("/paged")
    public PagedModel<RewardDto> paged(
            @PageableDefault(size = 3, sort = "pointsCost") Pageable pageable) {
        // findAll(Pageable) came free with JpaRepository — no code in
        // RewardRepository. Page.map converts entities → DTOs and KEEPS the
        // metadata; PagedModel is the stable JSON wrapper Spring Data
        // recommends returning (a raw Page's JSON shape isn't guaranteed).
        Page<RewardDto> page = rewardRepository.findAll(pageable).map(RewardDto::from);
        return new PagedModel<>(page);
    }
}
