package com.nyaysetu.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class ReleaseConfigTests {

    @Test
    void applicationPropertiesSupportsRenderPortAndLiveDomains() throws Exception {
        Properties props = new Properties();
        try (var in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            props.load(in);
        }
        assertEquals("${PORT:${SERVER_PORT:8080}}", props.getProperty("server.port"));
        String cors = props.getProperty("cors.allowed.origins", "");
        assertTrue(cors.contains("https://www.nyayasetu.website"));
        assertTrue(cors.contains("https://nyayasetu.website"));
        assertFalse(cors.contains("*"));
        assertTrue(props.getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri", "")
                .contains("${CLERK_ISSUER:"));
    }

    @Test
    void allFlywayMigrationsV1ThroughV10ArePresent() throws Exception {
        var resources = new PathMatchingResourcePatternResolver().getResources("classpath:db/migration/V*__*.sql");
        assertEquals(10, resources.length);
        for (var r : resources) {
            String sql = new String(r.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertFalse(sql.isBlank(), "Migration should not be blank: " + r.getFilename());
        }
    }
}
