package com.leavedesk.holiday.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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

/** Real-HTTP checks for the SCRUM-6 holiday endpoints with HS256 tokens signed by the test (AC 1, 2, 3, 5, 8, 9, 10, 15, 16). */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HolidaySignedTokenIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    // The application treats the property value's raw UTF-8 bytes as the HS256 key.
    private static final String TEST_SIGNING_KEY = generateSigningKey();
    private static final String OTHER_SIGNING_KEY = generateSigningKey();
    private static final String ISSUER = "leavedesk-test";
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
    void missingTokenOnHolidayListReturns401ProblemWithBearerChallenge() throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder(uri("/api/v1/holidays"))
                .GET()
                .build());

        assertProblem(response, 401, "Authentication required");
        assertEquals("Bearer", response.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE).orElse(null));
    }

    @Test
    void allThreeRolesReadHolidayListWithSignedTokens() throws Exception {
        JsonNode created = createHoliday(hrToken(), "2027-01-26", "Republic Day");
        String holidayId = created.get("id").asText();

        for (String role : List.of("EMPLOYEE", "MANAGER", "HR")) {
            HttpResponse<String> response = get("/api/v1/holidays", tokenForRole(role));

            assertEquals(200, response.statusCode(), "role " + role + " body: " + response.body());
            assertTrue(contentType(response).contains(MediaType.APPLICATION_JSON_VALUE),
                    "role " + role + " content type: " + contentType(response));
            JsonNode holiday = findHolidayById(OBJECT_MAPPER.readTree(response.body()), holidayId);
            assertNotNull(holiday, "role " + role + " body: " + response.body());
            assertEquals("2027-01-26", holiday.get("date").asText());
            assertEquals("Republic Day", holiday.get("name").asText());
        }
    }

    @Test
    void hrCreatesUpdatesAndDeletesHolidayEndToEnd() throws Exception {
        String hrToken = hrToken();
        HttpResponse<String> createResponse = postJson("/api/v1/hr/holidays", hrToken,
                "{\"date\":\"2027-03-08\",\"name\":\"Holi\"}");

        assertEquals(201, createResponse.statusCode(), createResponse.body());
        assertTrue(contentType(createResponse).contains(MediaType.APPLICATION_JSON_VALUE),
                contentType(createResponse));
        assertTrue(createResponse.headers().firstValue(HttpHeaders.LOCATION).isEmpty());
        JsonNode created = OBJECT_MAPPER.readTree(createResponse.body());
        String holidayId = created.get("id").asText();
        assertNotNull(holidayId);
        assertEquals("2027-03-08", created.get("date").asText());
        assertEquals("Holi", created.get("name").asText());

        // AC 1: the created holiday appears in subsequent GET responses.
        HttpResponse<String> listAfterCreate = get("/api/v1/holidays", tokenForRole("EMPLOYEE"));
        assertEquals(200, listAfterCreate.statusCode(), listAfterCreate.body());
        JsonNode listedAfterCreate = findHolidayById(
                OBJECT_MAPPER.readTree(listAfterCreate.body()), holidayId);
        assertNotNull(listedAfterCreate, listAfterCreate.body());
        assertEquals("2027-03-08", listedAfterCreate.get("date").asText());

        // AC 3: PUT returns the updated holiday and later GET responses show the updates.
        HttpResponse<String> updateResponse = putJson("/api/v1/hr/holidays/" + holidayId, hrToken,
                "{\"date\":\"2027-03-09\",\"name\":\"Holi Festival\"}");
        assertEquals(200, updateResponse.statusCode(), updateResponse.body());
        JsonNode updated = OBJECT_MAPPER.readTree(updateResponse.body());
        assertEquals(holidayId, updated.get("id").asText());
        assertEquals("2027-03-09", updated.get("date").asText());
        assertEquals("Holi Festival", updated.get("name").asText());

        HttpResponse<String> yearListAfterUpdate = get("/api/v1/holidays?year=2027", tokenForRole("MANAGER"));
        assertEquals(200, yearListAfterUpdate.statusCode(), yearListAfterUpdate.body());
        JsonNode listedAfterUpdate = findHolidayById(
                OBJECT_MAPPER.readTree(yearListAfterUpdate.body()), holidayId);
        assertNotNull(listedAfterUpdate, yearListAfterUpdate.body());
        assertEquals("2027-03-09", listedAfterUpdate.get("date").asText());
        assertEquals("Holi Festival", listedAfterUpdate.get("name").asText());

        // AC 8: DELETE returns 204 with no body and the holiday leaves both list variants.
        HttpResponse<String> deleteResponse = send(
                HttpRequest.newBuilder(uri("/api/v1/hr/holidays/" + holidayId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken)
                        .DELETE()
                        .build());
        assertEquals(204, deleteResponse.statusCode(), deleteResponse.body());
        assertEquals("", deleteResponse.body());

        HttpResponse<String> listAfterDelete = get("/api/v1/holidays", tokenForRole("EMPLOYEE"));
        assertEquals(200, listAfterDelete.statusCode(), listAfterDelete.body());
        assertNull(findHolidayById(OBJECT_MAPPER.readTree(listAfterDelete.body()), holidayId));

        HttpResponse<String> yearListAfterDelete = get("/api/v1/holidays?year=2027", tokenForRole("HR"));
        assertEquals(200, yearListAfterDelete.statusCode(), yearListAfterDelete.body());
        assertNull(findHolidayById(OBJECT_MAPPER.readTree(yearListAfterDelete.body()), holidayId));
    }

    @Test
    void hrDuplicateCreateReturns409Problem() throws Exception {
        String hrToken = hrToken();
        createHoliday(hrToken, "2027-08-15", "Independence Day");

        HttpResponse<String> duplicate = postJson("/api/v1/hr/holidays", hrToken,
                "{\"date\":\"2027-08-15\",\"name\":\"Duplicate Independence Day\"}");

        assertProblem(duplicate, 409, "Holiday date already exists");

        HttpResponse<String> list = get("/api/v1/holidays?year=2027", hrToken);
        assertEquals(200, list.statusCode(), list.body());
        JsonNode holidays = OBJECT_MAPPER.readTree(list.body());
        int matchingDate = 0;
        for (JsonNode holiday : holidays) {
            if ("2027-08-15".equals(holiday.path("date").asText())) {
                matchingDate++;
                assertEquals("Independence Day", holiday.get("name").asText());
            }
        }
        assertEquals(1, matchingDate);
        assertFalse(list.body().contains("Duplicate Independence Day"));
    }

    @Test
    void hrDuplicateMoveReturns409Problem() throws Exception {
        String hrToken = hrToken();
        String gandhiJayantiId = createHoliday(hrToken, "2027-10-02", "Gandhi Jayanti").get("id").asText();
        String diwaliId = createHoliday(hrToken, "2027-11-01", "Diwali").get("id").asText();

        HttpResponse<String> move = putJson("/api/v1/hr/holidays/" + gandhiJayantiId, hrToken,
                "{\"date\":\"2027-11-01\",\"name\":\"Moved Gandhi Jayanti\"}");

        assertProblem(move, 409, "Holiday date already exists");

        HttpResponse<String> list = get("/api/v1/holidays?year=2027", hrToken);
        assertEquals(200, list.statusCode(), list.body());
        JsonNode holidays = OBJECT_MAPPER.readTree(list.body());
        JsonNode moved = findHolidayById(holidays, gandhiJayantiId);
        assertNotNull(moved, list.body());
        assertEquals("2027-10-02", moved.get("date").asText());
        assertEquals("Gandhi Jayanti", moved.get("name").asText());
        JsonNode other = findHolidayById(holidays, diwaliId);
        assertNotNull(other, list.body());
        assertEquals("2027-11-01", other.get("date").asText());
        assertEquals("Diwali", other.get("name").asText());
        assertFalse(list.body().contains("Moved Gandhi Jayanti"));
    }

    @Test
    void hrInvalidHolidayPayloadAndInvalidYearReturn400Problem() throws Exception {
        String hrToken = hrToken();
        HttpResponse<String> listBefore = get("/api/v1/holidays", hrToken);
        assertEquals(200, listBefore.statusCode(), listBefore.body());

        assertProblem(postJson("/api/v1/hr/holidays", hrToken,
                "{\"date\":\"not-a-date\",\"name\":\"Bad Date\"}"), 400, "Request validation failed");
        assertProblem(postJson("/api/v1/hr/holidays", hrToken,
                "{\"name\":\"Missing Date\"}"), 400, "Request validation failed");
        assertProblem(postJson("/api/v1/hr/holidays", hrToken,
                "{\"date\":\"2027-01-01\",\"name\":\"   \"}"), 400, "Request validation failed");
        assertProblem(postJson("/api/v1/hr/holidays", hrToken, "{not-json"),
                400, "Request validation failed");
        assertProblem(putJson("/api/v1/hr/holidays/" + UUID.randomUUID(), hrToken,
                "{\"date\":\"not-a-date\",\"name\":\"Bad Date\"}"), 400, "Request validation failed");

        for (String invalidYear : List.of("202", "20261", "abcd", "")) {
            HttpResponse<String> response = get("/api/v1/holidays?year=" + invalidYear, hrToken);
            assertProblem(response, 400, "Request validation failed");
            assertFalse(response.body().contains("\"id\""), response.body());
        }

        HttpResponse<String> listAfter = get("/api/v1/holidays", hrToken);
        assertEquals(200, listAfter.statusCode(), listAfter.body());
        assertEquals(listBefore.body(), listAfter.body());
    }

    @Test
    void employeeAndManagerHolidayWritesReturn403Problem() throws Exception {
        String hrToken = hrToken();
        HttpResponse<String> listBefore = get("/api/v1/holidays", hrToken);
        assertEquals(200, listBefore.statusCode(), listBefore.body());
        String anyHolidayId = UUID.randomUUID().toString();

        for (String role : List.of("EMPLOYEE", "MANAGER")) {
            String token = tokenForRole(role);

            assertProblem(postJson("/api/v1/hr/holidays", token,
                    "{\"date\":\"2027-05-01\",\"name\":\"Blocked Holiday\"}"),
                    403, "Access denied");
            assertProblem(putJson("/api/v1/hr/holidays/" + anyHolidayId, token,
                    "{\"date\":\"2027-05-01\",\"name\":\"Blocked Holiday\"}"),
                    403, "Access denied");
            assertProblem(send(HttpRequest.newBuilder(uri("/api/v1/hr/holidays/" + anyHolidayId))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .DELETE()
                    .build()), 403, "Access denied");
        }

        HttpResponse<String> listAfter = get("/api/v1/holidays", hrToken);
        assertEquals(200, listAfter.statusCode(), listAfter.body());
        assertEquals(listBefore.body(), listAfter.body());
    }

    @Test
    void wrongKeyTokenIsRejectedWith401Problem() throws Exception {
        String wrongKeyHrToken = token(OTHER_SIGNING_KEY, Instant.now().plusSeconds(3600), "HR");

        HttpResponse<String> listResponse = get("/api/v1/holidays", wrongKeyHrToken);
        assertProblem(listResponse, 401, "Authentication required");
        assertEquals("Bearer", listResponse.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE).orElse(null));

        HttpResponse<String> writeResponse = postJson("/api/v1/hr/holidays", wrongKeyHrToken,
                "{\"date\":\"2027-05-01\",\"name\":\"Blocked Holiday\"}");
        assertProblem(writeResponse, 401, "Authentication required");
        assertEquals("Bearer", writeResponse.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE).orElse(null));
    }

    private JsonNode createHoliday(String token, String date, String name) throws Exception {
        HttpResponse<String> response = postJson("/api/v1/hr/holidays", token,
                "{\"date\":\"" + date + "\",\"name\":\"" + name + "\"}");
        assertEquals(201, response.statusCode(), response.body());
        return OBJECT_MAPPER.readTree(response.body());
    }

    private String hrToken() throws Exception {
        return tokenForRole("HR");
    }

    private String tokenForRole(String role) throws Exception {
        return token(TEST_SIGNING_KEY, Instant.now().plusSeconds(3600), role);
    }

    private String token(String signingKey, Instant expiresAt, String... roles) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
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

    private HttpResponse<String> postJson(String path, String token, String body) throws Exception {
        return send(HttpRequest.newBuilder(uri(path))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build());
    }

    private HttpResponse<String> putJson(String path, String token, String body) throws Exception {
        return send(HttpRequest.newBuilder(uri(path))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .PUT(HttpRequest.BodyPublishers.ofString(body))
                .build());
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static String contentType(HttpResponse<String> response) {
        return response.headers().firstValue(HttpHeaders.CONTENT_TYPE).orElse("");
    }

    private static void assertProblem(HttpResponse<String> response, int expectedStatus, String expectedDetail) {
        assertEquals(expectedStatus, response.statusCode(), response.body());
        assertTrue(contentType(response).contains(MediaType.APPLICATION_PROBLEM_JSON_VALUE),
                "expected application/problem+json but was " + contentType(response));
        assertTrue(response.body().contains(expectedDetail), response.body());
    }

    private static JsonNode findHolidayById(JsonNode holidays, String holidayId) {
        if (holidays == null || !holidays.isArray()) {
            return null;
        }
        for (JsonNode holiday : holidays) {
            if (holidayId.equals(holiday.path("id").asText())) {
                return holiday;
            }
        }
        return null;
    }
}
