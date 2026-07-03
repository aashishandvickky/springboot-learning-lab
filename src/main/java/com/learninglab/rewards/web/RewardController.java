package com.learninglab.rewards.web;

import com.learninglab.rewards.repository.RewardRepository;
import com.learninglab.rewards.service.NotFoundException;
import com.learninglab.rewards.web.dto.RewardDto;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 📖 WHAT THIS IS — the reward catalog API. Read MemberController first
 * for the annotation vocabulary; nothing new here, which is itself the
 * lesson: once you can read one Spring controller, you can read them all.
 *
 *   GET /api/rewards                → the catalog
 *   GET /api/rewards?category=Home  → filtered
 *   GET /api/rewards/{id}           → one reward, or 404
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
}
