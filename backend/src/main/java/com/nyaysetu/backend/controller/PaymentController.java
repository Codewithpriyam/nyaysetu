package com.nyaysetu.backend.controller;

import com.nyaysetu.backend.dto.PaymentDto;
import com.nyaysetu.backend.model.*;
import com.nyaysetu.backend.repository.LawyerProfileRepository;
import com.nyaysetu.backend.repository.PaymentRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
public class PaymentController {
    private final PaymentRepository paymentRepository;
    private final LawyerProfileRepository lawyerProfileRepository;

    public PaymentController(PaymentRepository payments, LawyerProfileRepository profiles) {
        this.paymentRepository = payments;
        this.lawyerProfileRepository = profiles;
    }

    // Read-only access to historical payment evidence.
    @GetMapping("/payments/{id}/screenshot")
    public ResponseEntity<?> screenshot(@AuthenticationPrincipal User user, @PathVariable Long id) {
        var payment = paymentRepository.findById(id).orElse(null);
        if (payment == null) return ResponseEntity.notFound().build();
        var c = payment.getConsultation();
        if (!user.getId().equals(c.getUser().getId()) && user.getRole() != Role.ADMIN
                && !(user.getRole() == Role.LAWYER && c.getLawyer() != null && c.getLawyer().getUser() != null
                && user.getId().equals(c.getLawyer().getUser().getId()))) return ResponseEntity.status(403).build();
        return com.nyaysetu.backend.service.PrivateFiles.download("screenshots", c.getUser().getId(), payment.getPaymentScreenshot());
    }

    @GetMapping("/me/payments")
    public ResponseEntity<?> getMyPayments(@AuthenticationPrincipal User user) {
        if (user == null) return ResponseEntity.status(401).build();

        List<Payment> list = paymentRepository.findByConsultationUserIdOrderByCreatedAtDesc(user.getId());
        List<PaymentDto> dtos = list.stream().map(PaymentDto::fromEntity).collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }

    @GetMapping("/lawyer/payments")
    public ResponseEntity<?> getLawyerAssignedPayments(@AuthenticationPrincipal User user) {
        if (user == null) return ResponseEntity.status(401).build();

        Optional<LawyerProfile> lawyerOpt = lawyerProfileRepository.findByUserId(user.getId());
        if (lawyerOpt.isEmpty()) {
            return ResponseEntity.status(403).body("User is not an assigned LawyerProfile");
        }

        // OBJECT-LEVEL SECURITY: Return only payments for consultations assigned to THIS lawyer
        List<Payment> list = paymentRepository.findByConsultationLawyerIdOrderByCreatedAtDesc(lawyerOpt.get().getId());
        List<PaymentDto> dtos = list.stream().map(PaymentDto::fromEntity).collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }
}
