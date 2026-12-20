package com.nyaysetu.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nyaysetu.backend.repository.PaymentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Service;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
@EnableScheduling
@ConditionalOnProperty(name = "kafka.enabled", havingValue = "true")
public class TransactionEventPublisher {
    private final PaymentRepository payments;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;
    private final String topic;

    public TransactionEventPublisher(PaymentRepository payments, KafkaTemplate<String, String> kafka,
            ObjectMapper mapper, @Value("${PAYMENT_TOPIC:nyaysetu.payment.v1}") String topic) {
        this.payments = payments;
        this.kafka = kafka;
        this.mapper = mapper;
        this.topic = topic;
    }

    // Publish committed snapshots. Another update during delivery leaves the newer revision pending.
    @Scheduled(fixedDelayString = "${PAYMENT_SYNC_INTERVAL_MS:5000}")
    public void publish() throws Exception {
        for (var p : payments.pendingPublication(PageRequest.of(0, 50))) {
            var snapshot = Map.of("paymentId", p.getId(), "revision", p.getRevision(),
                    "amount", p.getAmount(), "status", p.getStatus(), "method", p.getPaymentMethod(),
                    "payout", p.getPayoutStatus());
            kafka.send(topic, p.getId().toString(), mapper.writeValueAsString(snapshot)).get(15, TimeUnit.SECONDS);
            payments.markPublished(p.getId(), p.getRevision());
        }
    }
}
