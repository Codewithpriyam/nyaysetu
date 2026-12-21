package com.nyaysetu.backend.booking;

import tools.jackson.databind.ObjectMapper;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.*;
import java.time.Instant;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.http.HttpStatus.*;

@RestController
public class DeliveryWebhook {
    private final MailEvents events;
    private final ObjectMapper mapper;
    private final String secret;

    public DeliveryWebhook(MailEvents events, ObjectMapper mapper, @Value("${RESEND_WEBHOOK_SECRET:}") String secret) {
        this.events = events;
        this.mapper = mapper;
        this.secret = secret;
    }

    @Transactional
    @PostMapping("/api/v1/email/resend/webhook")
    public void receive(@RequestHeader(value="svix-id",required=false) String id,
                        @RequestHeader(value="svix-timestamp",required=false) String time,
                        @RequestHeader(value="svix-signature",required=false) String signatures,
                        @RequestBody(required=false) byte[] raw) {
        if (!verified(id,time,signatures,raw)) throw new ResponseStatusException(UNAUTHORIZED);
        try {
            var payload = mapper.readTree(raw);
            if (payload == null) throw new ResponseStatusException(BAD_REQUEST);
            String state = switch (payload.path("type").asText()) {
                case "email.delivered" -> "DELIVERED";
                case "email.bounced" -> "BOUNCED";
                case "email.complained" -> "COMPLAINED";
                case "email.failed" -> "PROVIDER_FAILED";
                case "email.delivery_delayed" -> "DELAYED";
                case "email.suppressed" -> "SUPPRESSED";
                default -> "";
            };
            String message = payload.path("data").path("email_id").asText("");
            if (state.isEmpty() || message.isEmpty()) return;
            events.findLockedByProviderId(message).ifPresent(e -> {
                if (state.equals(e.state) || "COMPLAINED".equals(e.state)) return;
                if (!Set.of("RESEND_ACCEPTED","DELAYED").contains(e.state) && !"COMPLAINED".equals(state)) return;
                e.finish(state, "DELIVERED".equals(state) ? null : state);
                LoggerFactory.getLogger(DeliveryWebhook.class).info("Resend event={} state={}",e.id,state);
            });
        } catch (tools.jackson.core.JacksonException invalid) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
    }

    private boolean verified(String id,String time,String signatures,byte[] raw) {
        if (!secret.startsWith("whsec_") || id == null || id.isBlank() || time == null || !time.matches("[0-9]{10}")
                || signatures == null || raw == null || Math.abs(Instant.now().getEpochSecond()-Long.parseLong(time)) > 300)
            return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(Base64.getDecoder().decode(secret.substring(6)),"HmacSHA256"));
            mac.update((id+"."+time+".").getBytes(UTF_8));
            byte[] expected = mac.doFinal(raw);
            for (String sig : signatures.split(" ")) {
                if (sig.startsWith("v1,") && MessageDigest.isEqual(expected,Base64.getDecoder().decode(sig.substring(3))))
                    return true;
            }
        } catch (GeneralSecurityException | IllegalArgumentException ignored) {
            return false;
        }
        return false;
    }
}
