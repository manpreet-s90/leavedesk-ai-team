package com.leavedesk.security.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.leavedesk.error.api.GlobalExceptionHandler;
import com.leavedesk.leavetype.api.LeaveTypeController;
import com.leavedesk.leavetype.service.LeaveTypeService;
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

@WebMvcTest(LeaveTypeController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class LeaveTypeSecurityMvcTest {

    private static final String TEST_SIGNING_KEY = generateSigningKey();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LeaveTypeService leaveTypeService;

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
    void getLeaveTypesWithoutJwtReturns401Problem() throws Exception {
        mockMvc.perform(get("/api/v1/leave-types"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication required"))
                .andExpect(jsonPath("$.instance").value("/api/v1/leave-types"));

        verify(leaveTypeService, never()).list();
    }

    @Test
    void unauthenticatedRequestToUnmatchedPathReturns401Problem() throws Exception {
        mockMvc.perform(get("/api/v1/unconfigured"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication required"));
    }

    @Test
    void authenticatedRequestToUnmatchedPathReturns403Problem() throws Exception {
        mockMvc.perform(get("/api/v1/unconfigured").with(jwtWithRoles("HR")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Access denied"))
                .andExpect(jsonPath("$.instance").value("/api/v1/unconfigured"));
    }

    @Test
    void hrWritesWithoutJwtReturn401Problem() throws Exception {
        mockMvc.perform(post("/api/v1/hr/leave-types")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"COMPANY","name":"Company Leave"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication required"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/leave-types"));

        UUID leaveTypeId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        mockMvc.perform(put("/api/v1/hr/leave-types/{leaveTypeId}", leaveTypeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Renamed","active":true}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication required"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/leave-types/" + leaveTypeId));

        verify(leaveTypeService, never()).create(any());
        verify(leaveTypeService, never()).update(any(), any());
    }

    @Test
    void hrWritesWithEmployeeOrManagerJwtReturn403Problem() throws Exception {
        for (String role : List.of("EMPLOYEE", "MANAGER")) {
            mockMvc.perform(post("/api/v1/hr/leave-types")
                            .with(jwtWithRoles(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"code":"COMPANY","name":"Company Leave"}
                                    """))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").value("about:blank"))
                    .andExpect(jsonPath("$.title").value("Forbidden"))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.detail").value("Access denied"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/hr/leave-types"));

            UUID leaveTypeId = UUID.fromString("00000000-0000-0000-0000-000000000001");
            mockMvc.perform(put("/api/v1/hr/leave-types/{leaveTypeId}", leaveTypeId)
                            .with(jwtWithRoles(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"name":"Renamed","active":true}
                                    """))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").value("about:blank"))
                    .andExpect(jsonPath("$.title").value("Forbidden"))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.detail").value("Access denied"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/hr/leave-types/" + leaveTypeId));
        }

        verify(leaveTypeService, never()).create(any());
        verify(leaveTypeService, never()).update(any(), any());
    }
}
