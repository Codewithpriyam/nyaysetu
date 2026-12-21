package com.nyaysetu.backend.booking;

import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ResendMailerTests {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final String key = "re_" + UUID.randomUUID();
    private final String account = "owner@example.invalid";
    private final String from = "onboarding@resend.dev";

    @Test void bothEventsUseStableDistinctKeysAndOnlyOneRecipient() {
        var mail = new ResendMailer(builder,key,from,true,account);
        for (String event : new String[]{"schedule","schedule","rejection"}) {
            server.expect(requestTo("https://api.resend.com/emails")).andExpect(method(HttpMethod.POST))
                    .andExpect(header("Authorization","Bearer "+key))
                    .andExpect(header("Idempotency-Key","booking/"+event+"/123"))
                    .andExpect(jsonPath("$.from").value("NyayaSetu <"+from+">"))
                    .andExpect(jsonPath("$.to.length()").value(1))
                    .andExpect(jsonPath("$.to[0]").value(account))
                    .andExpect(jsonPath("$.subject").value(event))
                    .andRespond(withSuccess("{\"id\":\"message-id\"}",MediaType.APPLICATION_JSON));
        }
        for (String event : new String[]{"schedule","schedule","rejection"})
            assertEquals("RESEND_ACCEPTED",mail.send("123",event,account,event,"<p>Example</p>"));
        server.verify();
    }

    @Test void noClientDataRedirectOrMissingConfigurationBypass() {
        var mail = new ResendMailer(builder,key,from,true,account);
        assertEquals("TEST_BLOCKED",mail.send("123","schedule","other@example.invalid","Test","Private details"));
        assertFalse(new ResendMailer(builder,key,from,true,"").configured());
        assertFalse(new ResendMailer(builder,key,from,false,account).configured());
        assertFalse(new ResendMailer(builder,"",from,true,account).configured());
        server.verify();
    }

    @Test void previewsRequireMatchingAccountAndUseSampleDetails() {
        var mail = new ResendMailer(builder,key,from,true,account);
        var worker = new BookingMail(null,null,mail,null,null,null,"");
        assertEquals("DISABLED",worker.preview("stranger@example.invalid",false));
        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(jsonPath("$.to[0]").value(account))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString("Sample client")))
                .andRespond(withSuccess("{\"id\":\"example\"}",MediaType.APPLICATION_JSON));
        assertEquals("RESEND_ACCEPTED",worker.preview(account,false));
        server.verify();
    }

    @Test void throttlingPreservesQueueAndStopsRequests() {
        var mail = new ResendMailer(builder,key,from,true,account);
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After","120"));
        assertEquals("QUEUED",mail.send("123","schedule",account,"Test","Body"));
        assertTrue(mail.paused());
        assertEquals("QUEUED",mail.send("456","schedule",account,"Test","Body"));
        server.verify();
    }

    @Test void unsuccessfulResponsesAreRetryableInAdmin() {
        var mail = new ResendMailer(builder,key,from,true,account);
        server.expect(requestTo("https://api.resend.com/emails")).andRespond(withStatus(HttpStatus.FORBIDDEN));
        server.expect(requestTo("https://api.resend.com/emails")).andRespond(withSuccess("{}",MediaType.APPLICATION_JSON));
        for(int i=0;i<2;i++) assertEquals("FAILED",mail.send("123","rejection",account,"Test","Body"));
        server.verify();
    }
}
