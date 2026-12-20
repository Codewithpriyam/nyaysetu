package com.nyaysetu.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.nyaysetu.backend.model.*;
import com.nyaysetu.backend.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.http.HttpStatus.*;

@Service
public class RazorpayService {
    private final ConsultationRepository consultations;
    private final PaymentRepository payments;
    private final RestClient gateway;
    private final String key;
    private final String secret;
    private final double commission;

    public RazorpayService(ConsultationRepository consultations, PaymentRepository payments,
            RestClient.Builder client, @Value("${RAZORPAY_KEY_ID:}") String key,
            @Value("${RAZORPAY_KEY_SECRET:}") String secret,
            @Value("${platform.commission.rate:0.10}") double commission) {
        this.consultations = consultations;
        this.payments = payments;
        this.key = key;
        this.secret = secret;
        this.commission = commission;
        this.gateway = client.baseUrl("https://api.razorpay.com/v1")
                .defaultHeaders(headers -> headers.setBasicAuth(key, secret)).build();
    }

    public boolean enabled() {
        return key.startsWith("rzp_test_") && !secret.isBlank();
    }

    private Consultation owned(Long id, User user) {
        if (!enabled()) throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        var record = consultations.findLockedByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (record.getBookingId() != null) throw new ResponseStatusException(CONFLICT);
        return record;
    }

    static long paise(Double amount) {
        if (amount == null || !Double.isFinite(amount) || amount <= 0) throw new ResponseStatusException(CONFLICT);
        return BigDecimal.valueOf(amount).movePointRight(2).longValueExact();
    }

    @Transactional
    public Map<String, Object> order(Long id, User user) {
        var consultation = owned(id, user);
        var payment = payments.findByConsultationId(id).orElseGet(Payment::new);
        long amount = paise(consultation.getTotalAmount());
        if (!Set.of("REQUESTED", "ACCEPTED", "PAYMENT_PENDING").contains(consultation.getStatus())
                || !"PENDING".equals(payment.getStatus())) throw new ResponseStatusException(CONFLICT);
        if (payment.getId() == null) {
            var order = gateway.post().uri("/orders").body(Map.of("amount", amount, "currency", "INR",
                    "receipt", UUID.randomUUID().toString())).retrieve().body(JsonNode.class);
            if (order == null || !order.path("id").asText().startsWith("order_"))
                throw new ResponseStatusException(BAD_GATEWAY);
            payment.setConsultation(consultation);
            payment.setPaymentMethod("RAZORPAY");
            payment.setAmount(amount / 100.0);
            payment.setPlatformFee(Math.round(amount * commission) / 100.0);
            payment.setAdvocatePayout((amount - Math.round(amount * commission)) / 100.0);
            payment.setGatewayOrderId(order.get("id").asText());
            consultation.setStatus("PAYMENT_PENDING");
            payments.save(payment);
        } else if (!"RAZORPAY".equals(payment.getPaymentMethod())) {
            throw new ResponseStatusException(CONFLICT);
        }
        return Map.of("key", key, "order_id", payment.getGatewayOrderId(), "amount", amount, "currency", "INR");
    }

    @Transactional
    public void confirm(Long id, User user, String paymentId, String signature) throws java.security.GeneralSecurityException {
        var consultation = owned(id, user);
        var payment = payments.findByConsultationId(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (!"RAZORPAY".equals(payment.getPaymentMethod()) || paymentId == null || !paymentId.matches("pay_[A-Za-z0-9]+")
                || signature == null || !signature.matches("[a-fA-F0-9]{64}")) throw new ResponseStatusException(UNAUTHORIZED);
        String orderId = payment.getGatewayOrderId();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(UTF_8), "HmacSHA256"));
        if (!MessageDigest.isEqual(mac.doFinal((orderId + "|" + paymentId).getBytes(UTF_8)), HexFormat.of().parseHex(signature)))
            throw new ResponseStatusException(UNAUTHORIZED);
        if ("VERIFIED".equals(payment.getStatus()) && paymentId.equals(payment.getGatewaySessionId())) return;
        var remote = gateway.get().uri("/payments/{id}", paymentId).retrieve().body(JsonNode.class);
        if (remote == null || !orderId.equals(remote.path("order_id").asText())
                || !"INR".equals(remote.path("currency").asText()) || !"captured".equals(remote.path("status").asText())
                || remote.path("amount").asLong() != paise(payment.getAmount())
                || !"PAYMENT_PENDING".equals(consultation.getStatus())) throw new ResponseStatusException(CONFLICT);
        payment.setGatewaySessionId(paymentId);
        payment.setGatewayStatus("SUCCESS");
        payment.setStatus("VERIFIED");
        payment.setVerifiedAt(LocalDateTime.now());
        payment.setVerifiedBy("RAZORPAY_TEST");
        consultation.setStatus("PAYMENT_VERIFIED");
    }
}
