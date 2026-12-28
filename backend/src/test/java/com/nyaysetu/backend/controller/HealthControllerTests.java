package com.nyaysetu.backend.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HealthControllerTests {

    @TestConfiguration
    static class JwtFixture {
        @Bean
        JwtDecoder decoder() {
            return subject -> Jwt.withTokenValue(subject)
                    .header("alg", "RS256")
                    .subject(subject)
                    .claim("email", subject + "@example.invalid")
                    .claim("email_verified", true)
                    .build();
        }
    }

    @Autowired
    private MockMvc mvc;

    @Test
    void healthEndpointAllowsUnauthenticatedGetAndHeadOnly() throws Exception {
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"status\":\"UP\"}", true))
                .andExpect(jsonPath("$.status").value("UP"));

        mvc.perform(head("/health"))
                .andExpect(status().isOk());

        mvc.perform(post("/health"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void existingProtectedEndpointsStillRequireAuthentication() throws Exception {
        mvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/lawyers/stats"))
                .andExpect(status().isUnauthorized());
    }
}
