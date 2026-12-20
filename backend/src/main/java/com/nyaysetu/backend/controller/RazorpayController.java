package com.nyaysetu.backend.controller;

import com.nyaysetu.backend.model.User;
import com.nyaysetu.backend.service.RazorpayService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments/razorpay")
public class RazorpayController {
    private final RazorpayService service;

    public RazorpayController(RazorpayService service) {
        this.service = service;
    }

    @GetMapping
    public boolean enabled() { return service.enabled(); }

    @PostMapping("/{id}/order")
    public Map<String, Object> order(@PathVariable Long id, @AuthenticationPrincipal User user) {
        return service.order(id, user);
    }

    record Checkout(String razorpay_payment_id, String razorpay_signature) {}

    @PostMapping("/{id}/confirm")
    public void confirm(@PathVariable Long id, @AuthenticationPrincipal User user, @RequestBody Checkout data)
            throws java.security.GeneralSecurityException {
        service.confirm(id, user, data.razorpay_payment_id(), data.razorpay_signature());
    }
}
