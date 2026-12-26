package com.leavedesk.leavetype.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import com.leavedesk.leavetype.domain.DuplicateLeaveTypeCodeException;
import com.leavedesk.leavetype.domain.LeaveTypeCodeImmutableException;
import com.leavedesk.leavetype.domain.LeaveTypeNotFoundException;
import com.leavedesk.leavetype.service.LeaveTypeService;
import com.leavedesk.security.api.JwtRoleConverter;
import com.leavedesk.security.api.SecurityConfig;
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
class LeaveTypeControllerTest {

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
    void getLeaveTypesReturnsAllTypesWithActiveFlagForEmployeeManagerAndHr() throws Exception {
        UUID casualId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID earnedId = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID sickId = UUID.fromString("00000000-0000-0000-0000-000000000003");
        when(leaveTypeService.list()).thenReturn(List.of(
                new LeaveTypeResponse(casualId, "CASUAL", "Casual Leave", true),
                new LeaveTypeResponse(earnedId, "EARNED", "Earned Leave", false),
                new LeaveTypeResponse(sickId, "SICK", "Sick Leave", true)));

        for (String role : List.of("EMPLOYEE", "MANAGER", "HR")) {
            mockMvc.perform(get("/api/v1/leave-types").with(jwtWithRoles(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].id").value(casualId.toString()))
                    .andExpect(jsonPath("$[0].code").value("CASUAL"))
                    .andExpect(jsonPath("$[0].name").value("Casual Leave"))
                    .andExpect(jsonPath("$[0].active").value(true))
                    .andExpect(jsonPath("$[1].code").value("EARNED"))
                    .andExpect(jsonPath("$[1].active").value(false))
                    .andExpect(jsonPath("$[2].code").value("SICK"))
                    .andExpect(jsonPath("$[2].active").value(true));
        }

        verify(leaveTypeService, org.mockito.Mockito.times(3)).list();
    }

    @Test
    void createLeaveTypeReturns201ForHr() throws Exception {
        UUID createdId = UUID.fromString("00000000-0000-0000-0000-000000000010");
        when(leaveTypeService.create(any(LeaveTypeCreateRequest.class)))
                .thenReturn(new LeaveTypeResponse(createdId, "COMPANY", "Company Leave", true));

        mockMvc.perform(post("/api/v1/hr/leave-types")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"COMPANY","name":"Company Leave","active":true}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/leave-types/" + createdId))
                .andExpect(jsonPath("$.id").value(createdId.toString()))
                .andExpect(jsonPath("$.code").value("COMPANY"))
                .andExpect(jsonPath("$.name").value("Company Leave"))
                .andExpect(jsonPath("$.active").value(true));

        verify(leaveTypeService).create(new LeaveTypeCreateRequest("COMPANY", "Company Leave", true));
    }

    @Test
    void createWithOmittedActiveDefaultsToTrue() throws Exception {
        UUID createdId = UUID.fromString("00000000-0000-0000-0000-000000000011");
        when(leaveTypeService.create(any(LeaveTypeCreateRequest.class)))
                .thenReturn(new LeaveTypeResponse(createdId, "PARENTAL", "Parental Leave", true));

        mockMvc.perform(post("/api/v1/hr/leave-types")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"PARENTAL","name":"Parental Leave"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("PARENTAL"))
                .andExpect(jsonPath("$.active").value(true));

        // record canonical constructor defaults omitted active to true
        verify(leaveTypeService).create(new LeaveTypeCreateRequest("PARENTAL", "Parental Leave", null));
    }

    @Test
    void createWithMissingOrInvalidBodyReturns400Problem() throws Exception {
        mockMvc.perform(post("/api/v1/hr/leave-types")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"","name":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/leave-types"));

        mockMvc.perform(post("/api/v1/hr/leave-types")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed"));

        verify(leaveTypeService, never()).create(any());
    }

    @Test
    void createWithInvalidCodeFormatReturns400Problem() throws Exception {
        mockMvc.perform(post("/api/v1/hr/leave-types")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"study leave","name":"Study Leave"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/leave-types"));

        verify(leaveTypeService, never()).create(any());
    }

    @Test
    void createWithDuplicateCodeIgnoringCaseReturns409Problem() throws Exception {
        when(leaveTypeService.create(any(LeaveTypeCreateRequest.class)))
                .thenThrow(new DuplicateLeaveTypeCodeException("casual"));

        mockMvc.perform(post("/api/v1/hr/leave-types")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"CASUAL","name":"Casual Leave"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("Leave type code already exists"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/leave-types"));
    }

    @Test
    void updateChangesNameAndActiveKeepsCodeReturns200() throws Exception {
        UUID leaveTypeId = UUID.fromString("00000000-0000-0000-0000-000000000020");
        when(leaveTypeService.update(eq(leaveTypeId), any(LeaveTypeUpdateRequest.class)))
                .thenReturn(new LeaveTypeResponse(leaveTypeId, "CASUAL", "Personal Leave", false));

        mockMvc.perform(put("/api/v1/hr/leave-types/{leaveTypeId}", leaveTypeId)
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Personal Leave","active":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(leaveTypeId.toString()))
                .andExpect(jsonPath("$.code").value("CASUAL"))
                .andExpect(jsonPath("$.name").value("Personal Leave"))
                .andExpect(jsonPath("$.active").value(false));

        verify(leaveTypeService).update(leaveTypeId, new LeaveTypeUpdateRequest(null, "Personal Leave", false));
    }

    @Test
    void updateAttemptingCodeChangeIgnoringCaseReturns400Problem() throws Exception {
        UUID leaveTypeId = UUID.fromString("00000000-0000-0000-0000-000000000021");
        when(leaveTypeService.update(eq(leaveTypeId), any(LeaveTypeUpdateRequest.class)))
                .thenThrow(new LeaveTypeCodeImmutableException("SICK"));

        mockMvc.perform(put("/api/v1/hr/leave-types/{leaveTypeId}", leaveTypeId)
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"sick","name":"Casual Leave","active":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Leave type code cannot be changed"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/leave-types/" + leaveTypeId));
    }

    @Test
    void updateWithMissingOrInvalidBodyReturns400Problem() throws Exception {
        UUID leaveTypeId = UUID.fromString("00000000-0000-0000-0000-000000000022");

        mockMvc.perform(put("/api/v1/hr/leave-types/{leaveTypeId}", leaveTypeId)
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","active":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed"));

        mockMvc.perform(put("/api/v1/hr/leave-types/{leaveTypeId}", leaveTypeId)
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Casual Leave"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put("/api/v1/hr/leave-types/{leaveTypeId}", leaveTypeId)
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        verify(leaveTypeService, never()).update(any(), any());
    }

    @Test
    void updateUnknownLeaveTypeIdReturns404Problem() throws Exception {
        UUID unknownId = UUID.fromString("00000000-0000-0000-0000-000000000099");
        when(leaveTypeService.update(eq(unknownId), any(LeaveTypeUpdateRequest.class)))
                .thenThrow(new LeaveTypeNotFoundException(unknownId));

        mockMvc.perform(put("/api/v1/hr/leave-types/{leaveTypeId}", unknownId)
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New Name","active":true}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Leave type not found"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/leave-types/" + unknownId));
    }

    @Test
    void noDeleteLeaveTypeEndpointIsExposed() throws Exception {
        UUID leaveTypeId = UUID.fromString("00000000-0000-0000-0000-000000000030");

        mockMvc.perform(delete("/api/v1/hr/leave-types/{leaveTypeId}", leaveTypeId)
                        .with(jwtWithRoles("HR")))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Method Not Allowed"))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.detail").value("HTTP method not allowed"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/leave-types/" + leaveTypeId));

        verify(leaveTypeService, never()).create(any());
    }

    @Test
    void unexpectedFailureReturnsGeneric500ProblemWithoutLeakingDetails() throws Exception {
        when(leaveTypeService.list()).thenThrow(new RuntimeException("db-password=super-secret"));

        mockMvc.perform(get("/api/v1/leave-types").with(jwtWithRoles("EMPLOYEE")))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"))
                .andExpect(jsonPath("$.instance").value("/api/v1/leave-types"));
    }
}
