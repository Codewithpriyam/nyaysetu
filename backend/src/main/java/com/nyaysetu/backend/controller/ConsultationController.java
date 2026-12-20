package com.nyaysetu.backend.controller;

import com.nyaysetu.backend.dto.ConsultationResponseDto;
import com.nyaysetu.backend.model.*;
import com.nyaysetu.backend.repository.ConsultationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
public class ConsultationController {

    @Autowired
    private ConsultationRepository consultationRepository;

    @PostMapping("/consultations")
    public ResponseEntity<?> retired() {
        return ResponseEntity.status(410).body("Use verified booking checkout.");
    }

    @GetMapping("/me/consultations")
    public ResponseEntity<List<ConsultationResponseDto>> getMyConsultations(@AuthenticationPrincipal Object principal) {
        if (!(principal instanceof User user)) {
            return ResponseEntity.status(401).build();
        }

        List<Consultation> list = consultationRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
        List<ConsultationResponseDto> dtos = list.stream()
                .map(c -> {
                    boolean canSeeMeet = "READY".equalsIgnoreCase(c.getStatus()) ||
                                         "MEET_LINK_ADDED".equalsIgnoreCase(c.getStatus()) ||
                                         "SCHEDULED".equalsIgnoreCase(c.getStatus()) ||
                                         "COMPLETED".equalsIgnoreCase(c.getStatus());
                    return ConsultationResponseDto.fromEntity(c, canSeeMeet);
                })
                .collect(Collectors.toList());

        return ResponseEntity.ok(dtos);
    }
}
