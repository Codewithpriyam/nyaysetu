package com.nyaysetu.backend.booking;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import java.time.LocalDateTime;
import java.util.*;

public interface MailEvents extends JpaRepository<MailEvent,String> {
    List<MailEvent> findTop20ByStateAndDueAtLessThanEqualOrderByDueAtAsc(String state, LocalDateTime now);
    List<MailEvent> findByBookingIdOrderByUpdatedAtDesc(String bookingId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MailEvent> findLockedById(String id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MailEvent> findLockedByProviderId(String id);
}
