package com.nyaysetu.backend.config;

import com.nyaysetu.backend.model.Consultation;
import com.nyaysetu.backend.model.LawyerProfile;
import com.nyaysetu.backend.model.Payment;
import com.nyaysetu.backend.model.User;
import com.nyaysetu.backend.repository.AdvocateRepository;
import com.nyaysetu.backend.repository.ConsultationRepository;
import com.nyaysetu.backend.repository.LawyerProfileRepository;
import com.nyaysetu.backend.repository.PaymentRepository;
import com.nyaysetu.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(DataInitializer.class)
class DataInitializerTests {

    @Autowired
    private DataInitializer dataInitializer;

    @Autowired
    private AdvocateRepository advocateRepository;

    @Autowired
    private LawyerProfileRepository lawyerProfileRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ConsultationRepository consultationRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Test
    void classpathAdvocateSeedPopulatesEmptyDatabaseAndIsIdempotent() throws Exception {
        advocateRepository.deleteAllInBatch();
        lawyerProfileRepository.deleteAllInBatch();
        dataInitializer.run();

        long firstAdvocateCount = advocateRepository.count();
        assertEquals(25409L, firstAdvocateCount, "Advocates should load from classpath JSON resources");
        assertTrue(lawyerProfileRepository.findBySlug("prince-kumar").isPresent());
        assertTrue(lawyerProfileRepository.findBySlug("shruti").isPresent());

        // Second startup run must not duplicate advocates or profiles
        dataInitializer.run();

        assertEquals(firstAdvocateCount, advocateRepository.count());
        assertEquals(2, lawyerProfileRepository.count());
    }

    @Test
    void restartDoesNotPurgePendingPaymentsOrUsers() throws Exception {
        dataInitializer.run();
        LawyerProfile shruti = lawyerProfileRepository.findBySlug("shruti").orElseThrow();

        User user = new User();
        user.setClerkUserId("clerk_pending_test_user");
        user.setEmail("rahul.sharma@gmail.com");
        user.setFullName("Test Citizen");
        user = userRepository.save(user);

        Consultation consultation = new Consultation();
        consultation.setUser(user);
        consultation.setLawyer(shruti);
        consultation.setProblem("Pending payment retention regression check");
        consultation.setStatus("PAYMENT_PENDING");
        consultation = consultationRepository.save(consultation);

        Payment pending = new Payment();
        pending.setConsultation(consultation);
        pending.setAmount(500.0);
        pending.setStatus("PENDING");
        pending.setUtrNumber("PENDING-NYAYA-1-123456");
        pending = paymentRepository.save(pending);

        // Simulate server restart
        dataInitializer.run();

        assertTrue(userRepository.findById(user.getId()).isPresent());
        assertTrue(consultationRepository.findById(consultation.getId()).isPresent());
        Payment persisted = paymentRepository.findById(pending.getId()).orElse(null);
        assertNotNull(persisted);
        assertEquals("PENDING-NYAYA-1-123456", persisted.getUtrNumber());
    }
}
