package com.leavedesk.security.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.KeyGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real-HTTP checks with HS256 tokens signed by the test itself. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SignedTokenIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    // The application treats the property value's raw UTF-8 bytes as the HS256 key.
    private static final String TEST_SIGNING_KEY = generateSigningKey();
    private static final String OTHER_SIGNING_KEY = generateSigningKey();
    private static final String ISSUER = "leavedesk-test";
    private static final String OTHER_ISSUER = "another-issuer";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("leavedesk.security.jwt.test-signing-key", () -> TEST_SIGNING_KEY);
        registry.add("leavedesk.security.jwt.issuer", () -> ISSUER);
    }

    private static String generateSigningKey() {
        try {
            KeyGenerator keyGenerator = KeyGenerator.getInstance("HmacSHA256");
            keyGenerator.init(256);
            return Base64.getEncoder().encodeToString(keyGenerator.generateKey().getEncoded());
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to generate test signing key", ex);
        }
    }

    @Test
    void allThreeRolesCanReadTheList() throws Exception {
        for (String role : List.of("EMPLOYEE", "MANAGER", "HR")) {
            HttpResponse<String> response = get("/api/v1/leave-types",
                    token(TEST_SIGNING_KEY, Instant.now().plusSeconds(3600), role));

            assertEquals(200, response.statusCode(), "role " + role + " body: " + response.body());
            assertTrue(response.body().contains("CASUAL"), "role " + role + " body: " + response.body());
        }
    }

    @Test
    void hrCanCreateAndUpdateLeaveType() throws Exception {
        String hrToken = token(TEST_SIGNING_KEY, Instant.now().plusSeconds(3600), "HR");
        HttpResponse<String> createResponse = send(HttpRequest.newBuilder(uri("/api/v1/hr/leave-types"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"code\":\"STUDY\",\"name\":\"Study Leave\",\"active\":true}"))
                .build());

        assertEquals(201, createResponse.statusCode(), createResponse.body());
        JsonNode created = OBJECT_MAPPER.readTree(createResponse.body());
        assertEquals("STUDY", created.get("code").asText());
        String leaveTypeId = created.get("id").asText();
        assertNotNull(leaveTypeId);

        HttpResponse<String> updateResponse = send(
                HttpRequest.newBuilder(uri("/api/v1/hr/leave-types/" + leaveTypeId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .PUT(HttpRequest.BodyPublishers.ofString(
                                "{\"name\":\"Study Leave Updated\",\"active\":false}"))
                        .build());

        assertEquals(200, updateResponse.statusCode(), updateResponse.body());
        JsonNode updated = OBJECT_MAPPER.readTree(updateResponse.body());
        assertEquals("STUDY", updated.get("code").asText());
        assertEquals("Study Leave Updated", updated.get("name").asText());
        assertEquals(false, updated.get("active").asBoolean());
    }

    @Test
    void employeeAndManagerGet403ForWriting() throws Exception {
        String leaveTypeId = UUID.randomUUID().toString();
        for (String role : List.of("EMPLOYEE", "MANAGER")) {
            String token = token(TEST_SIGNING_KEY, Instant.now().plusSeconds(3600), role);

            HttpResponse<String> createResponse = send(
                    HttpRequest.newBuilder(uri("/api/v1/hr/leave-types"))
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .POST(HttpRequest.BodyPublishers.ofString(
                                    "{\"code\":\"COMPANY\",\"name\":\"Company Leave\"}"))
                            .build());
            assertEquals(403, createResponse.statusCode(), role + " body: " + createResponse.body());
            assertTrue(createResponse.body().contains("Access denied"));

            HttpResponse<String> updateResponse = send(
                    HttpRequest.newBuilder(uri("/api/v1/hr/leave-types/" + leaveTypeId))
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .PUT(HttpRequest.BodyPublishers.ofString(
                                    "{\"name\":\"Renamed\",\"active\":true}"))
                            .build());
            assertEquals(403, updateResponse.statusCode(), role + " body: " + updateResponse.body());
            assertTrue(updateResponse.body().contains("Access denied"));
        }
    }

    @Test
    void tokenSignedWithAnotherKeyReturns401() throws Exception {
        HttpResponse<String> response = get("/api/v1/leave-types",
                token(OTHER_SIGNING_KEY, Instant.now().plusSeconds(3600), "HR"));

        assertEquals(401, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue(HttpHeaders.CONTENT_TYPE)
                .map(contentType -> contentType.contains(MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                .orElse(false));
    }

    @Test
    void expiredTokenReturns401() throws Exception {
        HttpResponse<String> response = get("/api/v1/leave-types",
                token(TEST_SIGNING_KEY, Instant.now().minusSeconds(600), "HR"));

        assertEquals(401, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue(HttpHeaders.CONTENT_TYPE)
                .map(contentType -> contentType.contains(MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                .orElse(false));
    }

    @Test
    void tokenFromWrongIssuerReturns401() throws Exception {
        HttpResponse<String> response = get("/api/v1/leave-types",
                token(OTHER_ISSUER, TEST_SIGNING_KEY, Instant.now().plusSeconds(3600), "HR"));

        assertEquals(401, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue(HttpHeaders.CONTENT_TYPE)
                .map(contentType -> contentType.contains(MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                .orElse(false));
    }

    @Test
    void malformedTokenReturns401() throws Exception {
        HttpResponse<String> response = get("/api/v1/leave-types", "not-a-jwt");

        assertEquals(401, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue(HttpHeaders.CONTENT_TYPE)
                .map(contentType -> contentType.contains(MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                .orElse(false));
    }

    private String token(String signingKey, Instant expiresAt, String... roles) throws Exception {
        return token(ISSUER, signingKey, expiresAt, roles);
    }

    private String token(String issuer, String signingKey, Instant expiresAt, String... roles) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject("real-http-test-user")
                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                .expirationTime(Date.from(expiresAt))
                .claim("roles", List.of(roles))
                .build();
        SignedJWT signedJwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        signedJwt.sign(new MACSigner(signingKey.getBytes(StandardCharsets.UTF_8)));
        return signedJwt.serialize();
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        return send(HttpRequest.newBuilder(uri(path))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .GET()
                .build());
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
