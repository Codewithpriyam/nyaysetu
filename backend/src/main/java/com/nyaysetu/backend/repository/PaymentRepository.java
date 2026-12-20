package com.nyaysetu.backend.repository;

import com.nyaysetu.backend.model.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    @org.springframework.data.jpa.repository.Query("select p from Payment p where p.revision > p.publishedRevision order by p.id")
    List<Payment> pendingPublication(org.springframework.data.domain.Pageable limit);

    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update Payment p set p.publishedRevision = ?2 where p.id = ?1 and p.revision = ?2")
    void markPublished(Long id, long revision);

    Optional<Payment> findByConsultationId(Long consultationId);
    List<Payment> findByConsultationUserIdOrderByCreatedAtDesc(Long userId);
    List<Payment> findByConsultationLawyerIdOrderByCreatedAtDesc(Long lawyerId);
    Optional<Payment> findByIdAndConsultationLawyerId(Long id, Long lawyerId);
    Optional<Payment> findByIdAndConsultationUserId(Long id, Long userId);
    Optional<Payment> findByGatewaySessionId(String gatewaySessionId);
    Optional<Payment> findByGatewayOrderId(String gatewayOrderId);
    List<Payment> findAllByOrderByCreatedAtDesc();
}
