package com.nyaysetu.backend;

import com.nyaysetu.backend.config.ClerkJwtAuthenticationConverter;
import com.nyaysetu.backend.model.User;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static java.nio.charset.StandardCharsets.UTF_8;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"admin.email=admin@example.invalid", "lawyer.mappings=law@example.invalid=shruti,second@example.invalid=prince-kumar"})
@AutoConfigureMockMvc
@Transactional
class AccessTests {
    @org.springframework.boot.test.context.TestConfiguration
    static class Fixture {
        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Primary
        com.nyaysetu.backend.booking.BookingGateway fixtureGateway() {
            var builder = org.springframework.web.client.RestClient.builder();
            server = MockRestServiceServer.bindTo(builder).build();
            return new com.nyaysetu.backend.booking.BookingGateway(builder,"rzp_test_"+UUID.randomUUID(),secret,hook);
        }

        @org.springframework.context.annotation.Bean
        org.springframework.security.oauth2.jwt.JwtDecoder decoder() {
            return subject -> Jwt.withTokenValue(subject).header("alg", "RS256").subject(subject)
                    .claim("email", subject + "@example.invalid").claim("email_verified", true).build();
        }
    }

    @Autowired tools.jackson.databind.ObjectMapper mapper;
    @Autowired com.nyaysetu.backend.repository.LawyerProfileRepository profiles;

    @Test void mailPreviewIsAdminOnly() throws Exception {
        mvc.perform(post("/api/v1/admin/bookings/email-preview?declined=false").header("Authorization","Bearer citizen"))
                .andExpect(status().isForbidden());
    }

    @Test void userCannotPromoteViaQueryOrBody() throws Exception {
        mvc.perform(get("/api/v1/me?email=admin@example.invalid").header("Authorization", "Bearer citizen"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));
        mvc.perform(post("/api/v1/me/sync").header("Authorization", "Bearer citizen")
                .contentType("application/json").content(mapper.writeValueAsString(java.util.Map.of("email","admin@example.invalid"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));
        mvc.perform(get("/api/v1/admin/payments").header("Authorization", "Bearer citizen"))
                .andExpect(status().isForbidden());
    }

    @Test void privateCaseAndHistory() throws Exception {
        var data = mvc.perform(post("/api/v1/cases").header("Authorization", "Bearer citizen")
                .contentType("application/json").content(mapper.writeValueAsString(java.util.Map.of("title","Example"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String path = "/api/v1/cases/" + mapper.readTree(data).get("id").asLong();
        mvc.perform(get(path).header("Authorization", "Bearer stranger")).andExpect(status().isForbidden());
        mvc.perform(get(path).header("Authorization", "Bearer citizen")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/ai/history").header("Authorization", "Bearer stranger"))
                .andExpect(status().isOk());
    }

    @Autowired com.nyaysetu.backend.repository.ConsultationRepository consultations;
    @Autowired com.nyaysetu.backend.repository.PaymentRepository payments;

    @Test void razorpayRequiresOwnershipSignatureAndCapturedAmount() throws Exception {
        var owner = login("owner", "owner@example.invalid", true);
        var c = new com.nyaysetu.backend.model.Consultation();
        c.setUser(owner);
        c.setLawyer(profiles.findBySlug("shruti").orElseThrow());
        c.setProblem("Example");
        c.setStatus("REQUESTED");
        c.calculatePricingSnapshot(25.0, 20);
        consultations.save(c);
        var client = org.springframework.web.client.RestClient.builder();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(client).build();
        String secret = java.util.UUID.randomUUID().toString();
        var service = new com.nyaysetu.backend.service.RazorpayService(consultations, payments, client,
                "rzp_test_" + java.util.UUID.randomUUID(), secret, 0.10);
        var stranger = login("stranger", "stranger@example.invalid", true);
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.order(c.getId(), stranger));
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("https://api.razorpay.com/v1/orders"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath("$.amount").value(50000))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(
                        mapper.writeValueAsString(java.util.Map.of("id","order_demo")), org.springframework.http.MediaType.APPLICATION_JSON));
        for (int amount : new int[]{1, 50000}) {
            server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("https://api.razorpay.com/v1/payments/pay_demo"))
                    .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(
                            mapper.writeValueAsString(java.util.Map.of("order_id","order_demo", "currency","INR",
                                    "status","captured","amount",amount)), org.springframework.http.MediaType.APPLICATION_JSON));
        }
        assertEquals("order_demo", service.order(c.getId(), owner).get("order_id"));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.confirm(c.getId(), owner, "pay_demo", "0".repeat(64)));
        var mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(), "HmacSHA256"));
        String signature = java.util.HexFormat.of().formatHex(mac.doFinal("order_demo|pay_demo".getBytes()));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.confirm(c.getId(), owner, "pay_demo", signature));
        assertEquals("PAYMENT_PENDING", c.getStatus());
        service.confirm(c.getId(), owner, "pay_demo", signature);
        service.confirm(c.getId(), owner, "pay_demo", signature);
        assertEquals("PAYMENT_VERIFIED", c.getStatus());
        server.verify();
    }

    @Test void onlyRazorpayPaymentRoutesAreRegistered() {
        var routes = mappings.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream()).toList();
        assertTrue(routes.contains("/api/v1/payments/razorpay/webhook"));
        assertFalse(routes.stream().anyMatch(path -> path.contains("/youpi/") ||
                path.contains("simulate-success") || path.endsWith("upload-screenshot") ||
                (path.contains("/payments/") && (path.endsWith("/verify") || path.endsWith("/reject")))));
        assertFalse(routes.contains("/api/v1/payments"));
    }

    @Autowired org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping mappings;

    @Test void historicalPaymentsRemainPrivate() throws Exception {
        var lawyer = profiles.findBySlug("shruti").orElseThrow();
        mvc.perform(post("/api/v1/consultations").header("Authorization", "Bearer citizen"))
                .andExpect(status().isGone());
        var legacy = new com.nyaysetu.backend.model.Consultation();
        legacy.setUser(login("citizen","citizen@example.invalid", true));
        legacy.setLawyer(lawyer);
        legacy.setProblem("Example");
        legacy.calculatePricingSnapshot(lawyer.getPricePerMinute(), 20);
        var oldPayment = new com.nyaysetu.backend.model.Payment();
        oldPayment.setConsultation(consultations.save(legacy));
        oldPayment.setPaymentMethod("UPI");
        oldPayment.setAmount(legacy.getTotalAmount());
        payments.save(oldPayment);
        mvc.perform(get("/api/v1/me/payments").header("Authorization","Bearer citizen"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].paymentMethod").value("UPI"))
                .andExpect(jsonPath("$[0].amount").value(lawyer.getPricePerMinute() * 20));
        mvc.perform(get("/api/v1/me/payments").header("Authorization", "Bearer stranger"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Autowired MockMvc mvc;
    @Autowired ClerkJwtAuthenticationConverter converter;

    User login(String id, String email, boolean verified) {
        var token = Jwt.withTokenValue("fixture").header("alg", "RS256").subject(id)
                .claim("email", email).claim("email_verified", verified).build();
        return (User) converter.convert(token).getPrincipal();
    }

    @Test void exactVerifiedIdentityOnly() {
        assertEquals("USER", login("a", "admin@example.invalid", false).getRole().name());
        assertEquals("USER", login("b", "fakeadmin@example.invalid", true).getRole().name());
        assertEquals("ADMIN", login("c", "ADMIN@example.invalid", true).getRole().name());
        assertEquals("USER", login("c", "other@example.invalid", true).getRole().name());
    }

    @Test void eachVerifiedAdvocateGetsTheCorrectDashboardProfile() throws Exception {
        for (var entry : java.util.Map.of("law", "shruti", "second", "prince-kumar").entrySet()) {
            var profile = profiles.findBySlug(entry.getValue()).orElseThrow();
            String token = "Bearer " + entry.getKey();
            mvc.perform(get("/api/v1/me").header("Authorization", token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value("LAWYER"))
                    .andExpect(jsonPath("$.lawyerProfileId").value(profile.getId()));
            mvc.perform(get("/api/v1/lawyer/profile").header("Authorization", token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.slug").value(entry.getValue()));
        }
    }

    @Test void lawyerCannotTakeOverLinkedProfile() {
        assertEquals("LAWYER", login("law1", "law@example.invalid", true).getRole().name());
        assertEquals("USER", login("law2", "law@example.invalid", true).getRole().name());
    }

    @Test void privateRoutesRequireLogin() throws Exception {
        for (String path : new String[]{"me", "admin/users", "lawyer/requests", "me/payments",
                "bookings", "cases/1", "payments/razorpay"}) {
            mvc.perform(get("/api/v1/" + path)).andExpect(status().isUnauthorized());
        }
    }

    @Test void retiredWebhookHasNoPublicAccess() throws Exception {
        mvc.perform(post("/api/v1/payments/youpi/webhook").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Autowired com.nyaysetu.backend.repository.AdvocateRepository advocates;

    @Test void categoryOptionsAndPagesAreScopedToDistrict() throws Exception {
        for (int i = 0; i < 21; i++) {
            var advocate = new com.nyaysetu.backend.model.Advocate();
            advocate.setState("Jharkhand");
            advocate.setDistrict(i == 20 ? "Elsewhere" : "Filter District");
            advocate.setName("Advocate " + i);
            advocate.setSpecialization(i == 20 ? "Other" : i % 2 == 0 ? "Banking & Fraud" : "Civil");
            advocates.save(advocate);
        }
        mvc.perform(get("/api/v1/lawyers/categories").param("state", "Jharkhand")
                        .param("district", "Filter District").header("Authorization", "Bearer citizen"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0]").value("Banking & Fraud")).andExpect(jsonPath("$[1]").value("Civil"));
        mvc.perform(get("/api/v1/lawyers/search").param("district", "Filter District")
                        .param("category", "banking & fraud").param("page", "2").header("Authorization", "Bearer citizen"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(10))
                .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.advocates.length()").value(1))
                .andExpect(jsonPath("$.advocates[0].name").value("Advocate 18"));
        mvc.perform(get("/api/v1/lawyers/search").param("district", "Filter District")
                        .param("category", "Other").param("page", "1").header("Authorization", "Bearer citizen"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
    }

    @Test void districtResultsHaveNinePerPageAndNoOverlap() throws Exception {
        var expected = new java.util.ArrayList<Long>();
        for (int i = 0; i < 21; i++) {
            var advocate = new com.nyaysetu.backend.model.Advocate();
            advocate.setState("Jharkhand");
            advocate.setDistrict(i < 20 ? "Test District" : "Test District East");
            advocate.setName("Advocate " + i);
            Long id = advocates.save(advocate).getId();
            if (i < 20) expected.add(id);
        }
        var actual = new java.util.ArrayList<Long>();
        for (int page = 1; page <= 3; page++) {
            var json = mvc.perform(get("/api/v1/lawyers/search").param("district", "test district")
                            .param("page", String.valueOf(page)).header("Authorization", "Bearer citizen"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(20))
                    .andExpect(jsonPath("$.totalPages").value(3))
                    .andExpect(jsonPath("$.advocates.length()").value(page == 3 ? 2 : 9))
                    .andReturn().getResponse().getContentAsString();
            mapper.readTree(json).get("advocates").forEach(row -> actual.add(row.get("id").asLong()));
        }
        assertEquals(expected, actual);
        mvc.perform(get("/api/v1/lawyers/search?page=0").header("Authorization", "Bearer citizen"))
                .andExpect(status().isBadRequest());
    }

    @Test void advocateSearchAndPrivateAi() throws Exception {
        for (String path : new String[]{"lawyers/search", "lawyers/categories", "lawyers/profiles/shruti", "lawyers/stats",
                "categories", "legal-guides/property-rental"}) {
            mvc.perform(get("/api/v1/" + path)).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/v1/lawyers/search?state=Jharkhand&district=Ranchi").header("Authorization","Bearer citizen"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
        mvc.perform(get("/api/v1/ai/history")).andExpect(status().isUnauthorized());
        for (String endpoint : new String[]{"chat","case-context","generate-draft","analyze-document","roadmap"}) {
            mvc.perform(post("/api/v1/ai/" + endpoint).contentType("application/json").content("{}"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test void signedInUsersCanBrowseGuides() throws Exception {
        mvc.perform(get("/api/v1/categories").header("Authorization","Bearer citizen")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(9));
        mvc.perform(get("/api/v1/legal-guides/property-rental").header("Authorization","Bearer citizen")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/legal-guides/missing").header("Authorization","Bearer citizen")).andExpect(status().isNotFound());
    }

    static final String secret = UUID.randomUUID().toString(), hook = UUID.randomUUID().toString();
    static MockRestServiceServer server;
    static final String root = "/api/v1/bookings";
    static final String webhook = "/api/v1/payments/razorpay/webhook";
    static final String api = "https://api.razorpay.com/v1/";

    String sign(String data,String key) throws Exception {
        var mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(key.getBytes(UTF_8),"HmacSHA256"));
        return java.util.HexFormat.of().formatHex(mac.doFinal(data.getBytes(UTF_8)));
    }

    String apply(String suffix,boolean callback) throws Exception {
        var lawyer = profiles.findBySlug("shruti").orElseThrow();
        var details = new MockMultipartFile("details","details.json","application/json",
                mapper.writeValueAsBytes(Map.of("lawyerId",lawyer.getId(),"name","Citizen","mobile","9876543210",
                        "pin","834001","email","citizen@example.invalid","city","Ranchi","address","Street",
                        "category","Housing","subject","Question","problem","Deposit")));
        long before = consultations.count();
        var draft = mapper.readTree(mvc.perform(multipart(root).file(details)
                .file(new MockMultipartFile("files","agreement.pdf","application/octet-stream","%PDF-1.7".getBytes()))
                .header("Authorization","Bearer citizen")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String id = draft.get("id").asText();
        long amount = Math.round(lawyer.getPricePerMinute()*2000);
        assertEquals(amount,draft.get("amount").asLong());
        String attachment = root+"/"+id+"/files/"+draft.get("files").propertyNames().iterator().next();
        mvc.perform(get(attachment).header("Authorization","Bearer citizen")).andExpect(status().isOk());
        mvc.perform(get(attachment).header("Authorization","Bearer law")).andExpect(status().isNotFound());
        mvc.perform(post(root+"/"+id+"/order").header("Authorization","Bearer stranger")).andExpect(status().isNotFound());
        String order = "order_"+suffix, pay = "pay_"+suffix;
        var remote = Map.of("id",pay,"order_id",order,"amount",amount,"currency","INR","status","captured");
        server.reset();
        server.expect(requestTo(api+"orders")).andRespond(withSuccess(mapper.writeValueAsString(
                Map.of("id",order,"amount",amount,"currency","INR")),MediaType.APPLICATION_JSON));
        if (callback) server.expect(requestTo(api+"payments/"+pay)).andRespond(withSuccess(mapper.writeValueAsString(remote),MediaType.APPLICATION_JSON));
        for (int i=0;i<2;i++) mvc.perform(post(root+"/"+id+"/order").header("Authorization","Bearer citizen"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.order_id").value(order));
        assertEquals(before,consultations.count());
        var bad = new java.util.HashMap<String,Object>(remote);
        bad.put("amount",amount+1);
        var badPayload = mapper.writeValueAsString(Map.of("event","payment.captured","payload",Map.of("payment",Map.of("entity",bad))));
        mvc.perform(post(webhook).contentType(MediaType.APPLICATION_JSON)
                .content(badPayload).header("X-Razorpay-Signature",sign(badPayload,hook))).andExpect(status().isConflict());
        assertEquals(before,consultations.count());
        if (callback) mvc.perform(post(root+"/"+id+"/confirm").header("Authorization","Bearer citizen")
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of(
                        "razorpay_payment_id",pay,"razorpay_signature",sign(order+"|"+pay,secret)))))
                .andExpect(status().isOk());
        var data = mapper.writeValueAsString(Map.of("event","payment.captured","payload",Map.of("payment",Map.of("entity",remote))));
        for (int i=0;i<2;i++) mvc.perform(post(webhook).contentType(MediaType.APPLICATION_JSON)
                .content(data).header("X-Razorpay-Signature",sign(data,hook))).andExpect(status().isOk());
        assertEquals(before+1,consultations.count());
        mvc.perform(get(attachment).header("Authorization","Bearer law")).andExpect(status().isOk());
        mvc.perform(get(attachment).header("Authorization","Bearer second")).andExpect(status().isNotFound());
        server.verify();
        return id;
    }

    @Test void restrictBookingsAndPreventOverlap() throws Exception {
        login("law","law@example.invalid",true);
        login("second","second@example.invalid",true);
        var first = apply("one",true);
        var path = "/api/v1/lawyer/bookings/";
        mvc.perform(get(root).header("Authorization","Bearer second")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(root).header("Authorization","Bearer law")).andExpect(jsonPath("$[0].id").value(first));
        mvc.perform(get(root+"/"+first+"/receipt").header("Authorization","Bearer stranger")).andExpect(status().isNotFound());
        mvc.perform(get(root+"/"+first+"/receipt").header("Authorization","Bearer citizen")).andExpect(status().isOk());
        mvc.perform(post(path+first+"/accept").header("Authorization","Bearer second")).andExpect(status().isNotFound());
        var second = apply("two",false);
        for (var id : java.util.List.of(first,second)) {
            mvc.perform(post(path+id+"/accept").header("Authorization","Bearer law")).andExpect(status().isOk());
            mvc.perform(post(path+id+"/schedule").header("Authorization","Bearer law").contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of("minutes",30,"scheduledAt",java.time.LocalDate.now().plusDays(2)+"T12:00",
                            "meeting","https://meet.google.com/abc-defg-hij"))))
                    .andExpect(id.equals(first)?status().isOk():status().isConflict());
        }
    }

    @Test void rejectionRequiresReasonAndAdminRefund() throws Exception {
        login("law","law@example.invalid",true);
        var id = apply("three",false);
        var path = "/api/v1/lawyer/bookings/"+id+"/reject";
        mvc.perform(post(path).header("Authorization","Bearer law").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path).header("Authorization","Bearer law").contentType("application/json")
                .content("{\"text\":\"Conflict of interest\"}")).andExpect(status().isOk());
        long amount = Math.round(profiles.findBySlug("shruti").orElseThrow().getPricePerMinute()*2000);
        server.reset();
        server.expect(requestTo(api+"payments/pay_three/refund")).andRespond(withSuccess(mapper.writeValueAsString(
                Map.of("id","rfnd_example","payment_id","pay_three","currency","INR","amount",amount,"status","processed")),MediaType.APPLICATION_JSON));
        var refund = "/api/v1/admin/bookings/"+id+"/refund";
        mvc.perform(post(refund).header("Authorization","Bearer citizen")).andExpect(status().isForbidden());
        for(int i=0;i<2;i++) mvc.perform(post(refund).header("Authorization","Bearer admin")).andExpect(status().isOk());
        mvc.perform(get(root).header("Authorization","Bearer citizen")).andExpect(jsonPath("$[0].refund").value("PROCESSED"));
        server.verify();
    }

    @Test void unsignedRazorpayAndDisguisedWordFileRejected() throws Exception {
        mvc.perform(get(root)).andExpect(status().isUnauthorized());
        mvc.perform(post(webhook).contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(post(webhook).header("X-Razorpay-Signature","0".repeat(64)).contentType("application/json")
                .content("{}")).andExpect(status().isUnauthorized());
        var details = new MockMultipartFile("details","details.json","application/json",mapper.writeValueAsBytes(Map.of(
                "lawyerId",profiles.findBySlug("shruti").orElseThrow().getId(),"name","Citizen","mobile","9876543210",
                "pin","834001","email","citizen@example.invalid","city","Ranchi","address","Street",
                "category","Housing","subject","Question","problem","Deposit")));
        mvc.perform(multipart(root).file(details).file(new MockMultipartFile("files","fake.docx",
                "application/msword","not a word file".getBytes())).header("Authorization","Bearer citizen")).andExpect(status().isBadRequest());
    }

    @Autowired com.nyaysetu.backend.booking.MailEvents messages;

    @Test void reschedulingAndCancellationRetireObsoleteMail() throws Exception {
        login("law","law@example.invalid",true);
        var id = apply("four",true);
        String path = "/api/v1/lawyer/bookings/"+id;
        assertEquals(2,messages.findByBookingIdOrderByUpdatedAtDesc(id).size());
        mvc.perform(post(path+"/accept").header("Authorization","Bearer law")).andExpect(status().isOk());
        var date = java.time.LocalDate.now().plusDays(4);
        for(int n : new int[]{0,1,1}) {
            mvc.perform(post(path+(n==0?"/schedule":"/reschedule")).header("Authorization","Bearer law")
                    .contentType("application/json").content(mapper.writeValueAsString(Map.of("minutes",30,
                            "scheduledAt",date.plusDays(n)+"T12:00","meeting","https://meet.google.com/abc-defg-hij"))))
                    .andExpect(status().isOk());
        }
        String logs="/api/v1/admin/bookings/"+id+"/emails";
        mvc.perform(get(logs).header("Authorization","Bearer citizen")).andExpect(status().isForbidden());
        mvc.perform(get(logs).header("Authorization","Bearer admin"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(9))
                .andExpect(jsonPath("$[?(@.state == 'SUPERSEDED')]").value(org.hamcrest.Matchers.hasSize(3)));
        mvc.perform(post(root+"/"+id+"/cancel").header("Authorization","Bearer stranger")
                .contentType("application/json").content("{\"text\":\"Cancel\"}")).andExpect(status().isNotFound());
        mvc.perform(post(root+"/"+id+"/cancel").header("Authorization","Bearer citizen")
                .contentType("application/json").content("{\"text\":\"Unavailable\"}")).andExpect(status().isOk());
        mvc.perform(get(logs).header("Authorization","Bearer admin"))
                .andExpect(jsonPath("$.length()").value(11))
                .andExpect(jsonPath("$[?(@.state == 'SUPERSEDED')]").value(org.hamcrest.Matchers.hasSize(6)));
        mvc.perform(get(root).header("Authorization","Bearer citizen"))
                .andExpect(jsonPath("$[0].status").value("CANCELLED"));
    }

    @Test void paymentAndEmailWebhooksDoNotShareAuthentication() throws Exception {
        mvc.perform(post("/api/v1/email/resend/webhook").contentType("application/json")
                .header("X-Razorpay-Signature",sign("{}",hook)).content("{}")).andExpect(status().isUnauthorized());
    }
}
