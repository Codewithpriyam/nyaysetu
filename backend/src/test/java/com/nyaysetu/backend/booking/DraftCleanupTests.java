package com.nyaysetu.backend.booking;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class DraftCleanupTests {
    @Autowired DraftCleanup cleanup;
    @Autowired EntityManager db;

    @Test void expiresOnlyDraftsWithoutGatewayOrders() {
        var file = new BookingContent();
        file.id = UUID.randomUUID().toString();
        file.bytes = new byte[]{1};
        db.persist(file);
        var old = draft();
        old.files.put(file.id,"file.pdf");
        var pending = draft();
        pending.orderId = "order_example";
        db.flush();
        db.clear();
        cleanup.expire();
        db.flush();
        db.clear();
        assertNull(db.find(Booking.class,old.id));
        assertNull(db.find(BookingContent.class,file.id));
        assertNotNull(db.find(Booking.class,pending.id));
    }

    Booking draft() {
        var draft = new Booking();
        draft.id = UUID.randomUUID().toString();
        draft.createdAt = Booking.now().minusDays(2);
        db.persist(draft);
        return draft;
    }
}
