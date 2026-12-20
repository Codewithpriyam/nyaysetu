package com.nyaysetu.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.util.*;

@RestController
@RequestMapping({"/api/v1/categories", "/api/v1/legal-guides"})
public class GuideController {
    private final Map<String, JsonNode> guides = new LinkedHashMap<>();

    public GuideController(ObjectMapper mapper) throws IOException {
        try (var input = new ClassPathResource("legalGuides.json").getInputStream()) {
            for (JsonNode group : mapper.readTree(input)) {
                for (JsonNode guide : group.path("categories")) guides.put(guide.get("slug").asText(), guide);
            }
        }
    }

    @GetMapping
    public Collection<JsonNode> list() { return guides.values(); }

    @GetMapping("/{slug}")
    public JsonNode guide(@PathVariable String slug) {
        if (!guides.containsKey(slug)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return guides.get(slug);
    }
}
