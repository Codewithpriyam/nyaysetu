package com.nyaysetu.backend.booking;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonAutoDetect;

@Entity
@Table(name="booking_checkouts")
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY)
public class Booking {
    @Id @Column(length=36) String id;
    @Column(updatable=false) Long lawyerId;
    @Column(updatable=false) Long clientId;
    String advocate;
    String specialization;
    String name;
    String email;
    String mobile;
    String city;
    String address;
    String pin;
    String category;
    String subject;
    @Column(length=2000) String problem;
    int minutes;
    long amount;
    long commission;
    @Column(unique=true) String orderId;
    @Column(unique=true) String paymentId;
    Long consultationId;
    String status = "DRAFT";
    LocalDateTime createdAt = now();
    LocalDateTime paidAt;
    LocalDateTime decidedAt;
    LocalDateTime scheduledAt;
    LocalDateTime completedAt;
    String meeting;
    @Column(length=1500) String instructions;
    @Column(length=1500) String reason;
    String refund;
    String refundId;
    @JsonIgnore String refundKey;
    String delivery;
    int scheduleVersion;
    @Column(length=1500) String feedback;
    @Column(length=1500) String complaint;
    @Column(length=1500) String resolution;
    @ElementCollection(fetch=FetchType.EAGER)
    @CollectionTable(name="booking_files",joinColumns=@JoinColumn(name="booking_id"))
    @MapKeyColumn(name="file_id",length=36)
    @Column(name="filename")
    Map<String,String> files = new LinkedHashMap<>();

    static LocalDateTime now() { return LocalDateTime.now(ZoneId.of("Asia/Kolkata")); }
}
