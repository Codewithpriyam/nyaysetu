package com.nyaysetu.backend.service;

import com.nyaysetu.backend.model.Payment;
import com.nyaysetu.backend.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.POST;

class IntegrationContractTests {
    @Test
    void groqReadsMockedResponseAndRetainsDisclaimer() {
        var engine = new GroqAiEngine();
        var client = (RestTemplate) ReflectionTestUtils.getField(engine, "restTemplate");
        var server = MockRestServiceServer.bindTo(client).build();
        ReflectionTestUtils.setField(engine, "groqApiKey", UUID.randomUUID().toString());
        server.expect(method(POST)).andRespond(withSuccess("""
                {"choices":[{"message":{"content":"Sample"}}]}
                """, MediaType.APPLICATION_JSON));
        assertEquals("Sample" + GroqAiEngine.MANDATORY_DISCLAIMER,
                engine.generateCompletion("Test", "Fictional question"));
        server.verify();
    }

    @Test
    @SuppressWarnings("unchecked")
    void kafkaRetriesAfterFailureAndMarksOnlyAcknowledgedSnapshot() throws Exception {
        var repo = mock(PaymentRepository.class);
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        var mapper = JsonMapper.builder().build();
        var publisher = new TransactionEventPublisher(repo, kafka, mapper, "test-topic");
        var payment = new Payment();
        payment.setId(42L);
        payment.setAmount(125.75);
        payment.setStatus("VERIFIED");
        payment.setPaymentMethod("RAZORPAY");
        when(repo.pendingPublication(any())).thenReturn(List.of(payment));
        when(kafka.send(eq("test-topic"), eq("42"), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("offline")))
                .thenReturn(CompletableFuture.completedFuture(null));

        assertThrows(ExecutionException.class, publisher::publish);
        verify(repo, never()).markPublished(anyLong(), anyLong());
        publisher.publish();
        verify(repo).markPublished(42L, payment.getRevision());
        var payload = ArgumentCaptor.forClass(String.class);
        verify(kafka, times(2)).send(eq("test-topic"), eq("42"), payload.capture());
        for (String body : payload.getAllValues()) {
            assertEquals(mapper.readTree("""
                    {"paymentId":42,"revision":0,"amount":125.75,"status":"VERIFIED",
                     "method":"RAZORPAY","payout":"PENDING_SETTLEMENT"}
                    """), mapper.readTree(body));
        }
    }
}
