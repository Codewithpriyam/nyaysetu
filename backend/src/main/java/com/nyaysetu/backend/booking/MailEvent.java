package com.nyaysetu.backend.booking;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.Set;

@Entity
@Table(name="booking_mail")
public class MailEvent {
    enum Kind {
        CONFIRMED, NEW_REQUEST, ACCEPTED, SCHEDULED, RESCHEDULED, REMINDER_24H, REMINDER_1H,
        REJECTED, CANCELLED, ADVOCATE_CANCELLED, REFUNDED, COMPLETED;

        boolean meeting() {
            return this == SCHEDULED || this == RESCHEDULED || this == REMINDER_24H || this == REMINDER_1H;
        }
        boolean advocate() { return this == NEW_REQUEST || this == ADVOCATE_CANCELLED; }
    }

    @Id @Column(length=90) String id;
    @Column(length=36) String bookingId;
    @Enumerated(EnumType.STRING) Kind kind;
    int revision;
    String state = "QUEUED";
    LocalDateTime dueAt;
    LocalDateTime firstAttempt;
    LocalDateTime updatedAt;
    int attempts;
    String errorCode;
    @Column(unique=true) String providerId;
    String recipientHash;
    protected MailEvent() {}

    MailEvent(Booking b, Kind kind, LocalDateTime due) {
        this.bookingId = b.id;
        this.kind = kind;
        this.revision = kind.meeting() ? b.scheduleVersion : 0;
        this.id = bookingId + "-" + kind + "-" + revision;
        this.dueAt = due;
        this.updatedAt = Booking.now();
    }

    boolean current(Booking b, LocalDateTime now) {
        if (b.paidAt == null || b.paymentId == null) return false;
        if (kind.meeting()) {
            if (revision != b.scheduleVersion || !"SCHEDULED".equals(b.status)
                    || b.scheduledAt == null || !now.isBefore(b.scheduledAt)) return false;
            return kind != Kind.REMINDER_24H || now.isBefore(b.scheduledAt.minusHours(1));
        }
        return switch (kind) {
            case NEW_REQUEST -> "PENDING".equals(b.status);
            case ACCEPTED -> !Set.of("CANCELLED","COMPLETED").contains(b.status);
            case REFUNDED -> "PROCESSED".equals(b.refund);
            default -> true;
        };
    }

    void finish(String result, String error) {
        state = result;
        errorCode = error;
        updatedAt = Booking.now();
    }
}
