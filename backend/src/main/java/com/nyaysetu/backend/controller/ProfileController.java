package com.nyaysetu.backend.controller;

import com.nyaysetu.backend.model.*;
import com.nyaysetu.backend.repository.LawyerProfileRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/v1")
public class ProfileController {
    private final LawyerProfileRepository profiles;
    @org.springframework.beans.factory.annotation.Value("${booking.duration:20}") int duration;

    public ProfileController(LawyerProfileRepository profiles) {
        this.profiles = profiles;
    }

    record Profile(Long id, String slug, String name, Double pricePerMinute, String bio,
                   String languages, String specialization, int minutes, boolean available, boolean accepting) {
        static Profile from(LawyerProfile p, int minutes) {
            return new Profile(p.getId(), p.getSlug(), p.getName(), p.getPricePerMinute(),
                    p.getBio(), p.getLanguages(), p.getSpecialization(), minutes, Boolean.TRUE.equals(p.getIsAvailable()),
                    Boolean.TRUE.equals(p.getIsAcceptingClients()));
        }
    }

    @GetMapping("/lawyers/profiles/{slug}")
    public Profile publicProfile(@PathVariable String slug) {
        return Profile.from(profiles.findBySlug(slug).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)), duration);
    }

    private LawyerProfile own(User user) {
        return profiles.findByUserId(user.getId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    @GetMapping("/lawyer/profile")
    public Profile profile(@AuthenticationPrincipal User user) {
        return Profile.from(own(user), duration);
    }

    record Changes(String bio, String languages, Boolean available, Boolean accepting, String specialization, Double pricePerMinute) {}

    @PatchMapping("/lawyer/profile")
    public Profile update(@AuthenticationPrincipal User user, @RequestBody Changes changes) {
        var profile = own(user);
        if (changes.specialization() != null) {
            if (changes.specialization().length() > 180) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            profile.setSpecialization(changes.specialization().strip());
        }
        if (changes.pricePerMinute() != null) {
            double rate = changes.pricePerMinute();
            if (!Double.isFinite(rate) || rate < 1 || rate > 10000 || Math.round(rate * 100) / 100.0 != rate)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            profile.setPricePerMinute(rate);
        }
        if (changes.bio() != null) profile.setBio(changes.bio());
        if (changes.languages() != null) profile.setLanguages(changes.languages());
        if (changes.available() != null) profile.setIsAvailable(changes.available());
        if (changes.accepting() != null) profile.setIsAcceptingClients(changes.accepting());
        return Profile.from(profiles.save(profile), duration);
    }
}
