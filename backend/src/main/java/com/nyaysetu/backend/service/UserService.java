package com.nyaysetu.backend.service;

import com.nyaysetu.backend.dto.UserDto;
import com.nyaysetu.backend.model.Role;
import com.nyaysetu.backend.model.User;
import com.nyaysetu.backend.repository.LawyerProfileRepository;
import com.nyaysetu.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class UserService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LawyerProfileRepository lawyerProfileRepository;

    @Value("${admin.email:}")
    private String adminEmail;

    @Value("${lawyer.mappings:}")
    private String mappings;

    @Transactional
    public User getOrCreateUser(String subject, String verifiedEmail, String name) {
        User user = userRepository.findByClerkUserId(subject).orElseGet(User::new);
        if (user.getClerkUserId() != null && !subject.equals(user.getClerkUserId())) {
            throw new org.springframework.security.authentication.BadCredentialsException("Invalid subject");
        }
        user.setClerkUserId(subject);
        String email = verifiedEmail == null ? "" : verifiedEmail.trim();
        user.setEmail(email.isEmpty() ? subject + "@clerk.user" : email);
        if (name != null && !name.isBlank()) user.setFullName(name);
        if (user.getFullName() == null) user.setFullName("Citizen User");
        if (user.getId() == null) userRepository.save(user);

        var linked = lawyerProfileRepository.findByUserId(user.getId());
        Role role = user.isManuallyLinked() && linked.isPresent() ? Role.LAWYER : Role.USER;
        if (!email.isEmpty() && email.equalsIgnoreCase(adminEmail.trim())) {
            role = Role.ADMIN;
        } else if (!email.isEmpty() && !user.isManuallyLinked()) {
            for (String entry : mappings.split(",")) {
                String[] pair = entry.split("=", 2);
                if (pair.length != 2 || !pair[0].trim().equalsIgnoreCase(email)) continue;
                var profile = lawyerProfileRepository.findBySlug(pair[1].trim()).orElse(null);
                if (profile == null || (linked.isPresent() && !linked.get().getId().equals(profile.getId()))) break;
                if (profile.getUser() == null) profile.setUser(user);
                if (user.getId().equals(profile.getUser().getId())) role = Role.LAWYER;
                break;
            }
        }
        user.setRole(role);
        return user;
    }

    public UserDto getUserDto(User user) {
        UserDto dto = new UserDto();
        dto.setId(user.getId());
        dto.setClerkUserId(user.getClerkUserId());
        dto.setEmail(user.getEmail());
        dto.setFullName(user.getFullName());
        dto.setRole(user.getRole() != null ? user.getRole().name() : "USER");

        if (user.getRole() == Role.LAWYER) {
            lawyerProfileRepository.findByUserId(user.getId()).ifPresent(lp -> {
                dto.setLawyerProfileId(lp.getId());
            });
        }
        return dto;
    }
}
