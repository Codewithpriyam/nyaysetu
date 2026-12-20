package com.nyaysetu.backend.booking;

import jakarta.persistence.*;
import org.springframework.data.jpa.repository.*;
import java.util.*;

public interface BookingRepository extends JpaRepository<Booking,String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Booking> findLockedById(String id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Booking> findLockedByOrderId(String orderId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Booking> findLockedByPaymentId(String paymentId);
    List<Booking> findByLawyerIdAndPaidAtIsNotNullOrderByPaidAtDesc(Long lawyerId);
    List<Booking> findByClientIdAndPaidAtIsNotNullOrderByPaidAtDesc(Long clientId);
    List<Booking> findByPaidAtIsNotNullOrderByPaidAtDesc();
    List<Booking> findTop50ByOrderIdIsNullAndStatusAndCreatedAtBefore(String status, java.time.LocalDateTime before);
}

@Entity
@Table(name="booking_content")
class BookingContent {
    @Id @Column(length=36) String id;
    @Lob @Column(columnDefinition="LONGBLOB") byte[] bytes;
}

@Entity
@Table(name="booking_policy")
class BookingPolicy {
    @Id int id = 1;
    int basisPoints;
}
