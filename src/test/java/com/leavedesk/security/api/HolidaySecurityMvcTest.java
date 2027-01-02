package com.leavedesk.security.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.leavedesk.error.api.GlobalExceptionHandler;
import com.leavedesk.holiday.api.HolidayController;
import com.leavedesk.holiday.api.HolidayCreateRequest;
import com.leavedesk.holiday.api.HolidayResponse;
import com.leavedesk.holiday.api.HolidayUpdateRequest;
import com.leavedesk.holiday.service.HolidayService;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import javax.crypto.KeyGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Security tests for the SCRUM-6 holiday endpoints (AC 15, 16, 17). */
@WebMvcTest(HolidayController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class HolidaySecurityMvcTest {

    private static final String TEST_SIGNING_KEY = generateSigningKey();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HolidayService holidayService;

    @DynamicPropertySource
    static void securityProperties(DynamicPropertyRegistry registry) {
        registry.add("leavedesk.security.jwt.test-signing-key", () -> TEST_SIGNING_KEY);
        registry.add("leavedesk.security.jwt.issuer", () -> "leavedesk-test");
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

    private static JwtRequestPostProcessor jwtWithRoles(String... roles) {
        JwtRoleConverter roleConverter = new JwtRoleConverter();
        Converter<Jwt, Collection<GrantedAuthority>> authoritiesConverter =
                token -> roleConverter.convert(token).getAuthorities();
        return jwt()
                .authorities(authoritiesConverter)
                .jwt(jwt -> jwt
                        .issuer("leavedesk-test")
                        .subject("test-user")
                        .claim("roles", List.of(roles)));
    }

    @Test
    void getHolidaysWithoutJwtReturns401ProblemWithBearerChallenge() throws Exception {
        mockMvc.perform(get("/api/v1/holidays"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication required"))
                .andExpect(jsonPath("$.instance").value("/api/v1/holidays"));

        verify(holidayService, never()).list(any());
    }

    @Test
    void hrHolidayWritesWithoutJwtReturn401Problem() throws Exception {
        mockMvc.perform(post("/api/v1/hr/holidays")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-26","name":"Republic Day"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication required"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays"));

        UUID holidayId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        mockMvc.perform(put("/api/v1/hr/holidays/{holidayId}", holidayId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-27","name":"Renamed"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication required"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays/" + holidayId));

        mockMvc.perform(delete("/api/v1/hr/holidays/{holidayId}", holidayId))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication required"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays/" + holidayId));

        verify(holidayService, never()).create(any());
        verify(holidayService, never()).update(any(), any());
        verify(holidayService, never()).delete(any());
    }

    @Test
    void hrHolidayWritesWithEmployeeOrManagerJwtReturn403Problem() throws Exception {
        for (String role : List.of("EMPLOYEE", "MANAGER")) {
            mockMvc.perform(post("/api/v1/hr/holidays")
                            .with(jwtWithRoles(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"date":"2026-01-26","name":"Republic Day"}
                                    """))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").value("about:blank"))
                    .andExpect(jsonPath("$.title").value("Forbidden"))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.detail").value("Access denied"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays"));

            UUID holidayId = UUID.fromString("00000000-0000-0000-0000-000000000001");
            mockMvc.perform(put("/api/v1/hr/holidays/{holidayId}", holidayId)
                            .with(jwtWithRoles(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"date":"2026-01-27","name":"Renamed"}
                                    """))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title").value("Forbidden"))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.detail").value("Access denied"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays/" + holidayId));

            mockMvc.perform(delete("/api/v1/hr/holidays/{holidayId}", holidayId)
                            .with(jwtWithRoles(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title").value("Forbidden"))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.detail").value("Access denied"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays/" + holidayId));
        }

        verify(holidayService, never()).create(any());
        verify(holidayService, never()).update(any(), any());
        verify(holidayService, never()).delete(any());
    }

    @Test
    void hrHolidayWritesWithHrJwtAreAllowed() throws Exception {
        UUID createdId = UUID.fromString("00000000-0000-0000-0000-000000000010");
        when(holidayService.create(any(HolidayCreateRequest.class)))
                .thenReturn(new HolidayResponse(createdId, LocalDate.of(2026, 1, 26), "Republic Day"));
        UUID holidayId = UUID.fromString("00000000-0000-0000-0000-000000000011");
        when(holidayService.update(eq(holidayId), any(HolidayUpdateRequest.class)))
                .thenReturn(new HolidayResponse(holidayId, LocalDate.of(2026, 1, 27), "Republic Day Holiday"));

        mockMvc.perform(post("/api/v1/hr/holidays")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-26","name":"Republic Day"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(createdId.toString()));

        mockMvc.perform(put("/api/v1/hr/holidays/{holidayId}", holidayId)
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-27","name":"Republic Day Holiday"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Republic Day Holiday"));

        mockMvc.perform(delete("/api/v1/hr/holidays/{holidayId}", holidayId).with(jwtWithRoles("HR")))
                .andExpect(status().isNoContent());

        verify(holidayService).create(new HolidayCreateRequest(LocalDate.of(2026, 1, 26), "Republic Day"));
        verify(holidayService).update(
                holidayId, new HolidayUpdateRequest(LocalDate.of(2026, 1, 27), "Republic Day Holiday"));
        verify(holidayService).delete(holidayId);
    }

    @Test
    void unlistedHolidayPathsAndMethodsAreDeniedByDenyAll() throws Exception {
        UUID holidayId = UUID.fromString("00000000-0000-0000-0000-000000000020");

        mockMvc.perform(get("/api/v1/holidays/{holidayId}", holidayId).with(jwtWithRoles("HR")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Access denied"))
                .andExpect(jsonPath("$.instance").value("/api/v1/holidays/" + holidayId));

        mockMvc.perform(post("/api/v1/holidays")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-26","name":"Republic Day"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Access denied"))
                .andExpect(jsonPath("$.instance").value("/api/v1/holidays"));

        mockMvc.perform(get("/api/v1/holidays/{holidayId}", holidayId))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication required"));

        verifyNoInteractions(holidayService);
    }
}
