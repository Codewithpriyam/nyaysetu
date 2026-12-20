package com.nyaysetu.backend.booking;

import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class DraftCleanup {
    private final BookingRepository bookings;
    private final EntityManager db;
    private final TransactionTemplate transaction;
    private final int hours;

    public DraftCleanup(BookingRepository bookings, EntityManager db, TransactionTemplate transaction,
                        @Value("${booking.draft-hours:24}") int hours) {
        this.bookings = bookings;
        this.db = db;
        this.transaction = transaction;
        this.hours = Math.max(hours,1);
    }

    @Scheduled(fixedDelayString="PT1H")
    void expire() {
        var cutoff = Booking.now().minusHours(hours);
        for (var draft : bookings.findTop50ByOrderIdIsNullAndStatusAndCreatedAtBefore("DRAFT",cutoff)) {
            // Lock again because checkout can start between the initial scan and deletion.
            transaction.executeWithoutResult(tx -> bookings.findLockedById(draft.id).ifPresent(b -> {
                if (b.orderId != null || !"DRAFT".equals(b.status) || b.paidAt != null) return;
                var files = java.util.List.copyOf(b.files.keySet());
                db.remove(b);
                db.flush();
                for (String file : files) db.remove(db.getReference(BookingContent.class,file));
            }));
        }
    }
}
