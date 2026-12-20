package com.nyaysetu.backend.booking;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.http.HttpStatus.*;

@Component
public class BookingGateway {
    private final RestClient api;
    private final String key, secret, webhook;

    public BookingGateway(RestClient.Builder builder, @Value("${RAZORPAY_KEY_ID:}") String key,
            @Value("${RAZORPAY_KEY_SECRET:}") String secret, @Value("${RAZORPAY_WEBHOOK_SECRET:}") String webhook) {
        this.key = key;
        this.secret = secret;
        this.webhook = webhook;
        api = builder.baseUrl("https://api.razorpay.com/v1")
                .defaultHeaders(h -> h.setBasicAuth(key, secret)).build();
    }

    private void configured() {
        if (!key.startsWith("rzp_test_") || secret.isBlank() || webhook.isBlank())
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Razorpay test mode is not configured");
    }

    public Map<String,Object> order(Booking b) {
        configured();
        if (b.orderId == null) {
            var order = api.post().uri("/orders").body(Map.of("receipt",b.id,"currency","INR","amount",b.amount))
                    .retrieve().body(JsonNode.class);
            if (order == null || !order.path("id").asText().matches("order_[A-Za-z0-9]+")
                    || !matches(b,order)) throw new ResponseStatusException(BAD_GATEWAY);
            b.orderId = order.get("id").asText();
        }
        return Map.of("key",key,"order_id",b.orderId,"amount",b.amount,"currency","INR");
    }

    static boolean matches(Booking b, JsonNode data) {
        return "INR".equals(data.path("currency").asText()) && data.path("amount").isIntegralNumber()
                && data.path("amount").asLong() == b.amount;
    }

    public JsonNode checkout(Booking b, String id, String signature) {
        configured();
        if (b.orderId == null || id == null || !id.matches("pay_[A-Za-z0-9]+"))
            throw new ResponseStatusException(BAD_REQUEST);
        verify(secret,(b.orderId+"|"+id).getBytes(UTF_8),signature);
        var remote = api.get().uri("/payments/{id}",id).retrieve().body(JsonNode.class);
        if (remote == null || !id.equals(remote.path("id").asText())) throw new ResponseStatusException(BAD_GATEWAY);
        return remote;
    }

    public void authenticate(byte[] raw, String signature) {
        verify(webhook, raw, signature);
        configured();
    }

    private static void verify(String secret, byte[] raw, String signature) {
        if (secret.isBlank() || signature == null || !signature.matches("[0-9A-Fa-f]{64}"))
            throw new ResponseStatusException(UNAUTHORIZED);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(UTF_8),"HmacSHA256"));
            if (!MessageDigest.isEqual(mac.doFinal(raw),HexFormat.of().parseHex(signature)))
                throw new ResponseStatusException(UNAUTHORIZED);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public JsonNode refund(Booking b) {
        configured();
        if (b.refundId != null)
            return api.get().uri("/refunds/{id}", b.refundId).retrieve().body(JsonNode.class);
        return api.post().uri("/payments/{id}/refund",b.paymentId)
                .header("X-Refund-Idempotency",b.refundKey).body(Map.of("amount",b.amount,"receipt",b.id))
                .retrieve().body(JsonNode.class);
    }
}
