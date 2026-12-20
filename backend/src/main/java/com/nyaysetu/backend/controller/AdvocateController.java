package com.nyaysetu.backend.controller;

import com.nyaysetu.backend.model.Advocate;
import com.nyaysetu.backend.repository.AdvocateRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/lawyers")
public class AdvocateController {

    @Autowired
    private AdvocateRepository advocateRepository;

    private static final int PAGE_SIZE = 9;

    public record SearchPage(List<Advocate> advocates, long total, int totalPages) {}

    @GetMapping("/categories")
    public List<String> categories(@RequestParam String state, @RequestParam String district) {
        return advocateRepository.categories(state.trim(), district.trim());
    }

    @GetMapping("/search")
    public Object searchAdvocates(
            @RequestParam(required = false, defaultValue = "Jharkhand") String state,
            @RequestParam(required = false, defaultValue = "Ranchi") String district,
            @RequestParam(defaultValue = "") String category,
            @RequestParam(required = false) Integer page) {
        int number = page == null ? 1 : page;
        if (number < 1 || number > Integer.MAX_VALUE / PAGE_SIZE) {
            throw new IllegalArgumentException("Invalid page number");
        }
        var results = advocateRepository.search(
                state.trim(), district.trim(), category.trim(), PageRequest.of(number - 1, PAGE_SIZE));
        // Keep the array response for callers that omit the page parameter.
        if (page == null) return results.getContent();
        return new SearchPage(results.getContent(), results.getTotalElements(), results.getTotalPages());
    }

    @GetMapping("/stats")
    public Map<String, Object> getAdvocateStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalAdvocates", advocateRepository.count());
        stats.put("status", "UP");
        stats.put("service", "NyayaSetu Real Advocates Database API");
        return stats;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Advocate createAdvocate(@RequestBody Advocate advocate) {
        return advocateRepository.save(advocate);
    }
}
