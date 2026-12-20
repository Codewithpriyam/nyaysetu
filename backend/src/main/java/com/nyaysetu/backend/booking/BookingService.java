package com.nyaysetu.backend.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.nyaysetu.backend.model.*;
import com.nyaysetu.backend.repository.*;
import jakarta.persistence.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import static com.nyaysetu.backend.booking.MailEvent.Kind.*;

@Service
@Transactional
public class BookingService {
    private final EntityManager db;
    private final BookingRepository bookings;
    private final LawyerProfileRepository profiles;
    private final PaymentRepository payments;
    private final ConsultationRepository consultations;
    private final BookingGateway gateway;

    public BookingService(EntityManager db, BookingRepository bookings, LawyerProfileRepository profiles, PaymentRepository payments, ConsultationRepository consultations, BookingGateway gateway) {
        this.db = db;
        this.bookings = bookings;
        this.profiles = profiles;
        this.payments = payments;
        this.consultations = consultations;
        this.gateway = gateway;
    }

    @Value("${platform.commission.rate:0.10}") double defaultRate;
    @Value("${booking.duration:20}") int duration;

    public record Details(Long lawyerId, String name, String email, String mobile, String city,
                          String address, String pin, String category, String subject, String problem) {}
    public record Schedule(LocalDateTime scheduledAt, int minutes, String meeting, String instructions) {}

    static String required(String value, int max) {
        if (value == null || value.isBlank() || value.length() > max) throw new ResponseStatusException(BAD_REQUEST);
        return value.strip();
    }

    public int commission() {
        var p = db.find(BookingPolicy.class,1);
        return p == null ? (int)Math.round(defaultRate*10000) : p.basisPoints;
    }

    public void commission(int points) {
        if (points < 0 || points > 10000) throw new ResponseStatusException(BAD_REQUEST);
        var policy = new BookingPolicy();
        policy.basisPoints = points;
        db.merge(policy);
    }

    public Booking draft(User user, Details input, List<MultipartFile> files) {
        if (input.lawyerId == null || files.size() > 5) throw new ResponseStatusException(BAD_REQUEST);
        var lawyer = profiles.findById(input.lawyerId).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        var rate = lawyer.getPricePerMinute();
        if (!Boolean.TRUE.equals(lawyer.getIsAvailable()) || !Boolean.TRUE.equals(lawyer.getIsAcceptingClients())
                || rate == null || !Double.isFinite(rate) || rate <= 0 || duration <= 0)
            throw new ResponseStatusException(CONFLICT);
        var b = new Booking();
        b.id = UUID.randomUUID().toString();
        b.clientId = user.getId();
        b.lawyerId = lawyer.getId();
        b.advocate = lawyer.getName();
        b.specialization = lawyer.getSpecialization();
        b.minutes = duration;
        b.amount = BigDecimal.valueOf(rate).movePointRight(2).longValueExact() * duration;
        b.commission = Math.round(b.amount * commission() / 10000.0);
        b.name = required(input.name,100);
        b.email = required(input.email,254);
        b.mobile = required(input.mobile,13);
        b.pin = required(input.pin,6);
        if (!b.email.equalsIgnoreCase(user.getEmail()) || b.email.endsWith("@clerk.user")
                || !b.email.matches("[^\\s@,;<>]+@[^\\s@,;<>]+\\.[^\\s@,;<>]+")
                || !b.mobile.matches("(\\+91)?[6-9][0-9]{9}") || !b.pin.matches("[1-9][0-9]{5}"))
            throw new ResponseStatusException(BAD_REQUEST, "Check verified email, Indian mobile number and PIN");
        b.address = required(input.address,255);
        b.city = required(input.city,100);
        b.category = required(input.category,100);
        b.subject = required(input.subject,180);
        b.problem = required(input.problem,2000);
        for (var file : files) DocumentCheck.add(b,file,db);
        db.persist(b);
        return b;
    }

    public Booking owned(User user, String id) {
        var b = bookings.findLockedById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        boolean allowed = switch(user.getRole().name()) {
            case "ADMIN" -> b.paidAt != null;
            case "LAWYER" -> b.paidAt != null && profiles.findByUserId(user.getId())
                    .map(p -> p.getId().equals(b.lawyerId)).orElse(false);
            default -> user.getId().equals(b.clientId);
        };
        if (!allowed) throw new ResponseStatusException(NOT_FOUND);
        return b;
    }

    public List<Booking> list(User user) {
        return switch (user.getRole().name()) {
            case "ADMIN" -> bookings.findByPaidAtIsNotNullOrderByPaidAtDesc();
            case "LAWYER" -> profiles.findByUserId(user.getId())
                    .map(p -> bookings.findByLawyerIdAndPaidAtIsNotNullOrderByPaidAtDesc(p.getId())).orElse(List.of());
            default -> bookings.findByClientIdAndPaidAtIsNotNullOrderByPaidAtDesc(user.getId());
        };
    }

    static void expect(Booking b, String expected) {
        if (!expected.equals(b.status)) throw new ResponseStatusException(CONFLICT);
    }

    public Map<String,Object> order(User user,String id) {
        var b = owned(user,id);
        expect(b,"DRAFT");
        return gateway.order(b);
    }

    private void queue(Booking b, MailEvent.Kind kind) {
        db.persist(new MailEvent(b,kind,Booking.now()));
        b.delivery = "QUEUED";
    }

    private void reminder(Booking b, int hours, MailEvent.Kind kind) {
        var due = b.scheduledAt.minusHours(hours);
        if (due.isAfter(Booking.now())) db.persist(new MailEvent(b,kind,due));
    }

    public void confirm(User user,String id,String payment,String signature) {
        var b = owned(user,id);
        capture(b,gateway.checkout(b,payment,signature));
    }

    public void event(JsonNode payload) {
        var data = payload.path("payload");
        switch(payload.path("event").asText()) {
            case "payment.captured" -> {
                var p = data.path("payment").path("entity");
                bookings.findLockedByOrderId(p.path("order_id").asText()).ifPresent(b -> capture(b,p));
            }
            case "refund.processed", "refund.failed" -> {
                var r = data.path("refund").path("entity");
                bookings.findLockedByPaymentId(r.path("payment_id").asText()).ifPresent(b -> {
                    if (Set.of("REJECTED","CANCELLED").contains(b.status) && !"PROCESSED".equals(b.refund)
                            && (b.refundId == null || b.refundId.equals(r.path("id").asText()))) updateRefund(b,r);
                });
            }
        }
    }

    private void capture(Booking b, JsonNode p) {
        String id = p.path("id").asText();
        if (!id.matches("pay_[A-Za-z0-9]+") || !p.path("order_id").asText().equals(b.orderId)
                || !"captured".equals(p.path("status").asText()) || !BookingGateway.matches(b,p))
            throw new ResponseStatusException(CONFLICT);
        if (id.equals(b.paymentId)) return;
        expect(b,"DRAFT");
        b.paymentId = id;
        b.paidAt = Booking.now();
        var c = new Consultation();
        c.setBookingId(b.id);
        c.setUser(db.find(User.class,b.clientId));
        c.setLawyer(db.find(LawyerProfile.class,b.lawyerId));
        c.setProblem(b.problem);
        c.setCategory(b.category);
        c.calculatePricingSnapshot(b.amount / 100.0 / b.minutes,b.minutes);
        b.status = null;
        transition(b,c,"PENDING","RAZORPAY");
        var payment = new Payment();
        payment.setConsultation(c);
        payment.setAmount(b.amount/100.0);
        payment.setPlatformFee(b.commission/100.0);
        payment.setAdvocatePayout((b.amount-b.commission)/100.0);
        payment.setPayoutStatus("HELD");
        payment.setStatus("VERIFIED");
        payment.setPaymentMethod("RAZORPAY");
        payment.setGatewaySessionId(id);
        payment.setGatewayOrderId(b.orderId);
        payment.setGatewayStatus("SUCCESS");
        payment.setVerifiedAt(b.paidAt);
        payment.setVerifiedBy("RAZORPAY_TEST");
        payments.save(payment);
        queue(b,CONFIRMED);
        queue(b,NEW_REQUEST);
        if (c.getLawyer().getUser()!=null)
            db.persist(new Notification(c.getLawyer().getUser(),"New consultation request",b.id,"CONSULTATION_REQUEST"));
    }

    private void transition(Booking b, Consultation c, String next, String actor) {
        String old = b.status;
        b.status = next;
        c.setStatus(next);
        b.consultationId = consultations.save(c).getId();
        db.persist(new ConsultationStatusHistory(c,old,next,actor));
        db.persist(new Notification(c.getUser(),"Consultation "+next,b.id,"CONSULTATION"));
    }

    private Payment payment(Booking b) {
        return payments.findByConsultationId(b.consultationId).orElseThrow();
    }

    public void decide(User user,String id,boolean accept,String reason) {
        var b = owned(user,id);
        expect(b,"PENDING");
        b.decidedAt = Booking.now();
        if (!accept) {
            b.reason = required(reason,1500);
            b.refund = "REQUESTED";
            b.refundKey = UUID.randomUUID().toString();
            payment(b).setStatus("REFUND_PENDING");
            payment(b).setPayoutStatus("CANCELLED");
            queue(b,REJECTED);
        } else queue(b,MailEvent.Kind.ACCEPTED);
        transition(b,db.find(Consultation.class,b.consultationId),accept?"ACCEPTED":"REJECTED",user.getClerkUserId());
    }

    public void refund(User user,String id) {
        var b = owned(user,id);
        if (!Set.of("REJECTED","CANCELLED").contains(b.status)) throw new ResponseStatusException(CONFLICT);
        if ("PROCESSED".equals(b.refund)) return;
        if ("FAILED".equals(b.refund)) b.refundId = null;
        updateRefund(b,gateway.refund(b));
    }

    private void updateRefund(Booking b, JsonNode r) {
        if (r == null || !r.path("payment_id").asText().equals(b.paymentId) || !BookingGateway.matches(b,r)
                || !r.path("id").asText().matches("rfnd_[A-Za-z0-9]+"))
            throw new ResponseStatusException(CONFLICT);
        b.refundId = r.get("id").asText();
        b.refund = switch(r.path("status").asText()) {
            case "processed" -> "PROCESSED";
            case "failed" -> "FAILED";
            default -> "PROCESSING";
        };
        if ("FAILED".equals(b.refund)) b.refundKey = UUID.randomUUID().toString();
        if ("PROCESSED".equals(b.refund)) {
            payment(b).setStatus("REFUNDED");
            payment(b).setGatewayStatus("REFUNDED");
            queue(b,REFUNDED);
        }
    }

    public void checkSlot(Long lawyerId, Long clientId, Long current, LocalDateTime start, int minutes) {
        if (!start.isAfter(Booking.now())) throw new ResponseStatusException(BAD_REQUEST);
        // Serialize slot allocation for both participants. Locking reads see committed slots under MySQL repeatable read.
        db.find(LawyerProfile.class,lawyerId,LockModeType.PESSIMISTIC_WRITE);
        db.find(User.class,clientId,LockModeType.PESSIMISTIC_WRITE);
        var slots = db.createQuery("""
            select c from Consultation c where c.id <> :current and (c.lawyer.id=:lawyer or c.user.id=:client)
            and c.scheduledAt < :finish and c.status in ('SCHEDULED','READY','MEET_LINK_ADDED')
            """,Consultation.class).setParameter("current",current).setParameter("lawyer",lawyerId).setParameter("client",clientId)
                .setParameter("finish",start.plusMinutes(minutes))
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        if (slots.stream().anyMatch(c -> c.getScheduledAt().plusMinutes(c.getDurationMinutes()).isAfter(start)))
            throw new ResponseStatusException(CONFLICT,"Appointment overlaps an existing meeting");
    }

    private void retireMeetingEmails(Booking b) {
        var pending = db.createQuery("""
                select e from MailEvent e where e.bookingId=:id
                and e.state in ('QUEUED','FAILED','TEST_BLOCKED') and e.kind in :kinds
                """,MailEvent.class).setParameter("id",b.id)
                .setParameter("kinds",List.of(SCHEDULED,RESCHEDULED,REMINDER_24H,REMINDER_1H))
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        pending.forEach(e -> e.finish("SUPERSEDED",null));
    }

    public void cancel(User user, String id, String reason) {
        var b = owned(user,id);
        if (!Set.of("PENDING","ACCEPTED","SCHEDULED").contains(b.status)
                || (b.scheduledAt != null && !b.scheduledAt.isAfter(Booking.now())))
            throw new ResponseStatusException(CONFLICT);
        b.reason = required(reason,1500);
        retireMeetingEmails(b);
        b.refund = "REQUESTED";
        b.refundKey = UUID.randomUUID().toString();
        var p = payment(b);
        p.setStatus("REFUND_PENDING");
        p.setPayoutStatus("CANCELLED");
        var c = db.find(Consultation.class,b.consultationId);
        c.setMeetLink(null);
        b.meeting = null;
        transition(b,c,"CANCELLED",user.getClerkUserId());
        queue(b,CANCELLED);
        if (user.getId().equals(b.clientId)) queue(b,ADVOCATE_CANCELLED);
    }

    public void schedule(User user,String id,Schedule s, boolean change) {
        var b = owned(user,id);
        expect(b,change ? "SCHEDULED" : "ACCEPTED");
        if (change && !b.scheduledAt.isAfter(Booking.now())) throw new ResponseStatusException(CONFLICT);
        if (s.scheduledAt == null || !s.scheduledAt.isAfter(Booking.now()) || s.minutes < 1 || s.minutes > 480
                || !required(s.meeting,200).matches("https://meet\\.google\\.com/[a-z]{3}-[a-z]{4}-[a-z]{3}")
                || (s.instructions != null && s.instructions.length()>1500)) throw new ResponseStatusException(BAD_REQUEST);
        checkSlot(b.lawyerId,b.clientId,b.consultationId,s.scheduledAt,s.minutes);
        if (change) {
            if (s.scheduledAt.equals(b.scheduledAt) && b.minutes == s.minutes
                    && Objects.equals(b.meeting,s.meeting) && Objects.equals(b.instructions,s.instructions)) return;
            retireMeetingEmails(b);
        }
        b.scheduleVersion++;
        b.scheduledAt = s.scheduledAt;
        b.meeting = s.meeting;
        b.instructions = s.instructions;
        b.minutes = s.minutes;
        queue(b,change ? RESCHEDULED : SCHEDULED);
        reminder(b,24,REMINDER_24H);
        reminder(b,1,REMINDER_1H);
        var c = db.find(Consultation.class,b.consultationId);
        c.setScheduledAt(b.scheduledAt);
        c.setMeetLink(b.meeting);
        c.setDurationMinutes(b.minutes);
        transition(b,c,"SCHEDULED",user.getClerkUserId());
    }

    public void complete(User user,String id) {
        var b = owned(user,id);
        expect(b,"SCHEDULED");
        if (Booking.now().isBefore(b.scheduledAt.plusMinutes(b.minutes))) throw new ResponseStatusException(CONFLICT);
        b.completedAt = Booking.now();
        retireMeetingEmails(b);
        queue(b,COMPLETED);
        payment(b).setPayoutStatus("PENDING_SETTLEMENT");
        transition(b,db.find(Consultation.class,b.consultationId),"COMPLETED",user.getClerkUserId());
    }
}
