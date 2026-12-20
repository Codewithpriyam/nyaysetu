package com.nyaysetu.backend.booking;

import com.nyaysetu.backend.repository.LawyerProfileRepository;
import com.nyaysetu.backend.repository.UserRepository;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.*;
import static org.springframework.http.HttpStatus.*;

@Component
@EnableScheduling
class BookingMail {
    private static final org.slf4j.Logger log = LoggerFactory.getLogger(BookingMail.class);
    private final BookingRepository bookings;
    private final TransactionTemplate tx;
    private final ResendMailer mail;
    private final MailEvents events;
    private final LawyerProfileRepository profiles;
    private final UserRepository users;
    private final String site;

    BookingMail(BookingRepository bookings, TransactionTemplate tx, ResendMailer mail, MailEvents events,
                LawyerProfileRepository profiles, UserRepository users, @Value("${NYAYSETU_SITE_URL:}") String url) {
        this.bookings = bookings;
        this.tx = tx;
        this.mail = mail;
        this.events = events;
        this.profiles = profiles;
        this.users = users;
        this.site = url.matches("https://[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}/?") ? url.replaceFirst("/$","") : "";
    }

    @Scheduled(fixedDelayString="${booking.mail-delay:30000}")
    void dispatch() {
        if (!mail.configured() || (!mail.testMode() && site.isEmpty())) return;
        for (var item : events.findTop20ByStateAndDueAtLessThanEqualOrderByDueAtAsc("QUEUED",Booking.now())) {
            if (mail.paused()) break;
            try {
                // Lock the booking before the event, in the same order as cancellation/rescheduling.
                tx.executeWithoutResult(status -> bookings.findLockedById(item.bookingId).ifPresent(b ->
                    events.findLockedById(item.id).ifPresent(e -> process(b,e))));
            } catch (RuntimeException ex) {
                log.error("Mail worker failure event={} type={}",item.id,ex.getClass().getSimpleName());
            }
        }
    }

    private String address(Booking b, MailEvent e) {
        if (e.kind.advocate()) {
            var profile = profiles.findById(b.lawyerId).orElseThrow();
            var owner = profile.getUser();
            return owner == null || !"LAWYER".equals(owner.getRole().name()) ? null : owner.getEmail();
        }
        var client = users.findById(b.clientId).orElseThrow();
        return b.email.equalsIgnoreCase(client.getEmail()) ? client.getEmail() : null;
    }

    void process(Booking b, MailEvent e) {
        var now = Booking.now();
        if (!"QUEUED".equals(e.state) || e.dueAt.isAfter(now)) return;
        if (!e.current(b,now)) {
            record(b,e,"EXPIRED",null);
            return;
        }
        if (e.firstAttempt != null && !now.isBefore(e.firstAttempt.plusHours(23))) {
            record(b,e,"REVIEW_REQUIRED","IDEMPOTENCY_WINDOW");
            return;
        }
        String to = address(b,e);
        if (to == null || to.endsWith("@clerk.user")) {
            e.attempts++;
            retryLater(b,e,"NO_VERIFIED_RECIPIENT",300);
            return;
        }
        String hash;
        try {
            hash = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(to.toLowerCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
        if (e.recipientHash != null && !hash.equals(e.recipientHash)) {
            record(b,e,"REVIEW_REQUIRED","RECIPIENT_CHANGED");
            return;
        }
        var content = MailTemplate.render(b,e.kind,site,false);
        var result = mail.submit(b.id,e.kind.name()+"-"+e.revision,to,content.subject(),content.html());
        if (!"TEST_BLOCKED".equals(result.state())) {
            if (e.firstAttempt == null) e.firstAttempt = now;
            e.recipientHash = hash;
            e.attempts++;
        }
        if ("QUEUED".equals(result.state())) {
            retryLater(b,e,result.error(),result.retrySeconds());
            return;
        }
        e.providerId = result.providerId();
        record(b,e,result.state(),result.error());
    }

    private void retryLater(Booking b, MailEvent e, String code, long seconds) {
        if (e.attempts >= 6) {
            record(b,e,"FAILED",code);
            return;
        }
        e.dueAt = Booking.now().plusSeconds(Math.max(seconds,60L << Math.max(0,e.attempts-1)));
        record(b,e,"QUEUED",code);
    }

    private void record(Booking b, MailEvent e, String state, String error) {
        e.finish(state,error);
        b.delivery = state;
        log.info("Mail event={} state={} attempts={} error={}",e.id,state,e.attempts,error);
    }

    record Entry(String id, String kind, String state, int attempts, LocalDateTime dueAt,
                 LocalDateTime updatedAt, String errorCode, String providerId) {}

    List<Entry> history(Booking b) {
        return events.findByBookingIdOrderByUpdatedAtDesc(b.id).stream().map(e ->
                new Entry(e.id,e.kind.name(),e.state,e.attempts,e.dueAt,e.updatedAt,e.errorCode,e.providerId)).toList();
    }

    void retry(Booking b, String event) {
        var e = events.findLockedById(event).filter(row -> row.bookingId.equals(b.id))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (!Set.of("FAILED","TEST_BLOCKED").contains(e.state) || e.providerId != null || !e.current(b,Booking.now()))
            throw new ResponseStatusException(CONFLICT);
        e.dueAt = Booking.now();
        record(b,e,"QUEUED",null);
    }

    String preview(String email, boolean declined) {
        if (!mail.canPreview(email)) return "DISABLED";
        var today = Booking.now().toLocalDate();
        var sample = new Booking();
        sample.id = "preview-" + today;
        sample.name = "Sample client";
        sample.email = email;
        sample.advocate = "Sample advocate";
        sample.specialization = "Civil law";
        sample.scheduledAt = today.plusDays(1).atTime(10,0);
        sample.minutes = 20;
        sample.meeting = "https://meet.google.com/";
        sample.reason = declined ? "Sample scheduling conflict" : null;
        var kind = declined ? MailEvent.Kind.REJECTED : MailEvent.Kind.SCHEDULED;
        var template = MailTemplate.render(sample,kind,site,true);
        return mail.send(sample.id,kind.name(),email,template.subject(),template.html());
    }
}
