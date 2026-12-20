package com.nyaysetu.backend.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MailEventTests {
    @Test void onlyVerifiedSignedDeliveryUpdatesKnownMessages() throws Exception {
        byte[] secret = UUID.randomUUID().toString().getBytes(UTF_8);
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        byte[] raw = "{\"type\":\"email.delivered\",\"data\":{\"email_id\":\"abc\"}}".getBytes(UTF_8);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret,"HmacSHA256"));
        mac.update(("msg."+timestamp+".").getBytes(UTF_8));
        String sig = "v1," + Base64.getEncoder().encodeToString(mac.doFinal(raw));
        var repo = mock(MailEvents.class);
        var event = new MailEvent();
        event.state = "RESEND_ACCEPTED";
        when(repo.findLockedByProviderId("abc")).thenReturn(Optional.of(event));
        var webhook = new DeliveryWebhook(repo,new ObjectMapper(),"whsec_"+Base64.getEncoder().encodeToString(secret));
        assertThrows(ResponseStatusException.class,() -> webhook.receive("msg",timestamp,sig,"{}".getBytes()));
        assertThrows(ResponseStatusException.class,() -> webhook.receive("msg","1000000000",sig,raw));
        assertEquals("RESEND_ACCEPTED",event.state);
        webhook.receive("msg",timestamp,sig,raw);
        assertEquals("DELIVERED",event.state);
        var first = event.updatedAt;
        webhook.receive("msg",timestamp,sig,raw);
        assertEquals(first,event.updatedAt);
    }

    @Test void templatesOnlyExposeAuthenticatedDocumentLinks() {
        var b = new Booking();
        b.id = UUID.randomUUID().toString();
        b.name = "<client>";
        b.problem = "Sensitive history";
        b.files.put("file-id","private.pdf");
        b.meeting = "https://meet.google.com/abc-defg-hij";
        b.scheduledAt = Booking.now().plusDays(2);
        for (var kind: MailEvent.Kind.values()) {
            var html = MailTemplate.render(b,kind,"https://example.invalid",false).html();
            assertTrue(html.contains("logo-poster.png"));
            assertTrue(html.contains(kind.advocate()?"/lawyer/consultations":"/consultations"));
            assertFalse(html.contains("<client>") || html.contains("private.pdf") || html.contains("Sensitive history"));
            assertEquals(kind.meeting(),html.contains(b.meeting));
        }
    }

    @Test void temporaryFailureRetriesSameRequestToAssignedLawyerOnce() {
        var profile = new com.nyaysetu.backend.model.LawyerProfile();
        var advocate = new com.nyaysetu.backend.model.User();
        advocate.setRole(com.nyaysetu.backend.model.Role.LAWYER);
        advocate.setEmail("advocate@example.invalid");
        profile.setUser(advocate);
        var profiles = mock(com.nyaysetu.backend.repository.LawyerProfileRepository.class);
        when(profiles.findById(22L)).thenReturn(Optional.of(profile));
        var builder = org.springframework.web.client.RestClient.builder();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(builder).build();
        var transport = new ResendMailer(builder,"re_"+UUID.randomUUID(),"notifications@example.invalid",false,"");
        var worker = new BookingMail(null,null,transport,null,profiles,null,"https://site.example");
        var b = new Booking();
        b.id = "example";
        b.lawyerId = 22L;
        b.paidAt = Booking.now();
        b.paymentId = "payment";
        b.status = "PENDING";
        var e = new MailEvent(b,MailEvent.Kind.NEW_REQUEST,Booking.now());
        for (int i=0;i<2;i++) {
            server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.header(
                    "Idempotency-Key","booking/NEW_REQUEST-0/example"))
                    .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath("$.to[0]").value(advocate.getEmail()))
                    .andRespond(i==0 ? org.springframework.test.web.client.response.MockRestResponseCreators.withServerError()
                            : org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(
                                "{\"id\":\"accepted\"}",org.springframework.http.MediaType.APPLICATION_JSON));
        }
        worker.process(b,e);
        assertEquals("QUEUED",e.state);
        assertEquals("HTTP_500",e.errorCode);
        assertTrue(e.dueAt.isAfter(Booking.now()));
        worker.process(b,e);
        assertEquals(1,e.attempts);
        e.dueAt = Booking.now();
        worker.process(b,e);
        worker.process(b,e);
        assertEquals("RESEND_ACCEPTED",e.state);
        assertEquals("accepted",e.providerId);
        assertEquals(2,e.attempts);
        server.verify();
    }

    @Test void remindersExpireWhenReplacedOrTooLate() {
        var b = new Booking();
        b.status = "SCHEDULED";
        b.paidAt = Booking.now();
        b.paymentId = "payment";
        b.scheduledAt = Booking.now().plusDays(2);
        var reminder = new MailEvent(b,MailEvent.Kind.REMINDER_24H,b.scheduledAt.minusHours(24));
        assertTrue(reminder.current(b,reminder.dueAt));
        assertFalse(reminder.current(b,b.scheduledAt.minusMinutes(45)));
        b.scheduleVersion++;
        assertFalse(reminder.current(b,reminder.dueAt));
    }
}
