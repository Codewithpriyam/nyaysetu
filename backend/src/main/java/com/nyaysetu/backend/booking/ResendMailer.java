package com.nyaysetu.backend.booking;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Component
final class ResendMailer {
    private static final Pattern ADDRESS = Pattern.compile("[a-zA-Z0-9._%+'-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
    private final RestClient client;
    private final String key;
    private final String from;
    private final boolean test;
    private final String recipient;
    private volatile Instant resumeAt = Instant.MIN;

    @Autowired
    ResendMailer(@Value("${RESEND_API_KEY:}") String key, @Value("${MAIL_FROM:}") String from,
                 @Value("${RESEND_TEST_MODE:true}") boolean test,
                 @Value("${RESEND_TEST_RECIPIENT:}") String recipient) {
        this(http(), key, from, test, recipient);
    }

    private static RestClient.Builder http() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(7000);
        return RestClient.builder().requestFactory(factory);
    }

    ResendMailer(RestClient.Builder builder, String key, String from, boolean test, String recipient) {
        this.key = key.strip();
        this.from = from.strip();
        this.test = test;
        this.recipient = recipient.strip();
        client = builder.baseUrl("https://api.resend.com")
                .defaultHeader("User-Agent", "NyayaSetu/1.0").build();
    }

    boolean configured() {
        if (!key.startsWith("re_") || !ADDRESS.matcher(from).matches()) return false;
        return test ? ADDRESS.matcher(recipient).matches()
                : from.startsWith("notifications@") && !from.toLowerCase(java.util.Locale.ROOT).endsWith("@resend.dev");
    }

    boolean canPreview(String email) {
        return configured() && test && recipient.equalsIgnoreCase(email);
    }

    boolean testMode() { return test; }

    boolean paused() { return Instant.now().isBefore(resumeAt); }

    record Result(String state, String providerId, String error, long retrySeconds) {
        Result(String state,String error) { this(state,null,error,0); }
    }

    String send(String bookingId, String event, String to, String subject, String html) {
        return submit(bookingId,event,to,subject,html).state();
    }

    Result submit(String bookingId, String event, String to, String subject, String html) {
        if (!configured() || paused()) return new Result("QUEUED","UNAVAILABLE");
        if (test && !recipient.equalsIgnoreCase(to)) return new Result("TEST_BLOCKED","TEST_ONLY");
        if (to == null || !ADDRESS.matcher(to).matches()) return new Result("FAILED","INVALID_ADDRESS");
        try {
            JsonNode response = client.post().uri("/emails")
                    .headers(headers -> headers.setBearerAuth(key))
                    .header("Idempotency-Key", "booking/" + event + "/" + bookingId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("from", "NyaySetu <" + from + ">", "to", List.of(test ? recipient : to),
                            "subject", subject, "html", html))
                    .retrieve().body(JsonNode.class);
            String id = response == null ? "" : response.path("id").asText("");
            return id.isBlank() ? new Result("FAILED","NO_MESSAGE_ID") : new Result("RESEND_ACCEPTED",id,null,0);
        } catch (RestClientResponseException ex) {
            int code = ex.getStatusCode().value();
            if (code == 429) {
                var headers = ex.getResponseHeaders();
                String delay = headers == null ? null : headers.getFirst("Retry-After");
                long seconds = delay != null && delay.matches("[0-9]{1,8}") ? Long.parseLong(delay) : 3600;
                resumeAt = Instant.now().plusSeconds(Math.max(30,seconds));
                return new Result("QUEUED",null,"HTTP_429",Math.max(30,seconds));
            }
            boolean temporary = code >= 500 || code == 408 || (code == 409 &&
                    ex.getResponseBodyAsString().contains("concurrent_idempotent_requests"));
            return new Result(temporary ? "QUEUED" : "FAILED","HTTP_"+code);
        } catch (RestClientException ex) {
            return new Result("QUEUED","TRANSPORT");
        }
    }
}
