package com.leavedesk.holiday.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.leavedesk.error.api.GlobalExceptionHandler;
import com.leavedesk.holiday.domain.DuplicateHolidayDateException;
import com.leavedesk.holiday.domain.HolidayNotFoundException;
import com.leavedesk.holiday.service.HolidayService;
import com.leavedesk.security.api.JwtRoleConverter;
import com.leavedesk.security.api.SecurityConfig;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import javax.crypto.KeyGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.converter.Converter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Controller tests for SCRUM-6 holiday maintenance (AC 1–13, 17). */
@WebMvcTest(HolidayController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class HolidayControllerTest {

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

    private static ListAppender<ILoggingEvent> attachLogCapture() {
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);
        return appender;
    }

    private static void detachLogCapture(ListAppender<ILoggingEvent> appender) {
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        root.detachAppender(appender);
        appender.stop();
    }

    private static List<ILoggingEvent> loggedThrowables(
            ListAppender<ILoggingEvent> logs, String throwableMessagePart) {
        return logs.list.stream()
                .filter(event -> event.getThrowableProxy() != null)
                .filter(event -> event.getThrowableProxy().getMessage() != null)
                .filter(event -> event.getThrowableProxy().getMessage().contains(throwableMessagePart))
                .toList();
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
    void getHolidaysReturnsAllHolidaysOrderedByDateForEmployeeManagerAndHr() throws Exception {
        UUID republicDayId = UUID.fromString("00000000-0000-0000-0000-000000000101");
        UUID independenceDayId = UUID.fromString("00000000-0000-0000-0000-000000000102");
        UUID christmasId = UUID.fromString("00000000-0000-0000-0000-000000000103");
        when(holidayService.list(isNull())).thenReturn(List.of(
                new HolidayResponse(republicDayId, LocalDate.of(2026, 1, 26), "Republic Day"),
                new HolidayResponse(independenceDayId, LocalDate.of(2026, 8, 15), "Independence Day"),
                new HolidayResponse(christmasId, LocalDate.of(2026, 12, 25), "Christmas")));

        for (String role : List.of("EMPLOYEE", "MANAGER", "HR")) {
            mockMvc.perform(get("/api/v1/holidays").with(jwtWithRoles(role)))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].id").value(republicDayId.toString()))
                    .andExpect(jsonPath("$[0].date").value("2026-01-26"))
                    .andExpect(jsonPath("$[0].name").value("Republic Day"))
                    .andExpect(jsonPath("$[1].id").value(independenceDayId.toString()))
                    .andExpect(jsonPath("$[1].date").value("2026-08-15"))
                    .andExpect(jsonPath("$[1].name").value("Independence Day"))
                    .andExpect(jsonPath("$[2].id").value(christmasId.toString()))
                    .andExpect(jsonPath("$[2].date").value("2026-12-25"))
                    .andExpect(jsonPath("$[2].name").value("Christmas"));
        }

        verify(holidayService, times(3)).list(isNull());
    }

    @Test
    void getHolidaysReturns200EmptyArrayWhenNoneConfigured() throws Exception {
        when(holidayService.list(isNull())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/holidays").with(jwtWithRoles("EMPLOYEE")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("[]"));

        verify(holidayService).list(isNull());
    }

    @Test
    void getHolidaysWithYearPassesYearToServiceAndReturnsYearFilteredHolidays() throws Exception {
        UUID republicDayId = UUID.fromString("00000000-0000-0000-0000-000000000104");
        UUID christmasId = UUID.fromString("00000000-0000-0000-0000-000000000105");
        when(holidayService.list(2026)).thenReturn(List.of(
                new HolidayResponse(republicDayId, LocalDate.of(2026, 1, 26), "Republic Day"),
                new HolidayResponse(christmasId, LocalDate.of(2026, 12, 25), "Christmas")));

        mockMvc.perform(get("/api/v1/holidays").param("year", "2026").with(jwtWithRoles("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].date").value("2026-01-26"))
                .andExpect(jsonPath("$[1].date").value("2026-12-25"));

        verify(holidayService).list(2026);
        verify(holidayService, never()).list(isNull());
    }

    @Test
    void getHolidaysSerialisesDateAsIsoCalendarDate() throws Exception {
        UUID republicDayId = UUID.fromString("00000000-0000-0000-0000-000000000106");
        when(holidayService.list(isNull())).thenReturn(List.of(
                new HolidayResponse(republicDayId, LocalDate.of(2026, 1, 26), "Republic Day")));

        mockMvc.perform(get("/api/v1/holidays").with(jwtWithRoles("EMPLOYEE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].date").value("2026-01-26"))
                .andExpect(jsonPath("$[0].date").value(not(containsString("T"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"202", "20261", "abcd", ""})
    void getHolidaysWithInvalidYearReturns400ProblemForAllowedRoles(String invalidYear) throws Exception {
        for (String role : List.of("EMPLOYEE", "MANAGER", "HR")) {
            mockMvc.perform(get("/api/v1/holidays").param("year", invalidYear).with(jwtWithRoles(role)))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").value("about:blank"))
                    .andExpect(jsonPath("$.title").value("Bad Request"))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.detail").value("Request validation failed"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/holidays"));
        }

        verify(holidayService, never()).list(any());

        // D3 sub-question (docs/approvals/SCRUM-6-decisions.md): 0000 is a valid four-digit year
        // and is not one of AC 11's invalid examples, so it is accepted with 200 OK [].
        when(holidayService.list(0)).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/holidays").param("year", "0000").with(jwtWithRoles("EMPLOYEE")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
        verify(holidayService).list(0);
    }

    @Test
    void createHolidayReturns201WithBodyAndNoLocationHeaderForHr() throws Exception {
        UUID createdId = UUID.fromString("00000000-0000-0000-0000-000000000110");
        when(holidayService.create(any(HolidayCreateRequest.class)))
                .thenReturn(new HolidayResponse(createdId, LocalDate.of(2026, 1, 26), "Republic Day"));

        mockMvc.perform(post("/api/v1/hr/holidays")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-26","name":"Republic Day"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.id").value(createdId.toString()))
                .andExpect(jsonPath("$.date").value("2026-01-26"))
                .andExpect(jsonPath("$.name").value("Republic Day"));

        verify(holidayService).create(new HolidayCreateRequest(LocalDate.of(2026, 1, 26), "Republic Day"));
    }

    @Test
    void createHolidayWithMissingOrBlankNameReturns400ProblemWithoutCallingService() throws Exception {
        for (String body : List.of(
                "{\"date\":\"2026-01-26\"}",
                "{\"date\":\"2026-01-26\",\"name\":\"\"}",
                "{\"date\":\"2026-01-26\",\"name\":\"   \"}")) {
            mockMvc.perform(post("/api/v1/hr/holidays")
                            .with(jwtWithRoles("HR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").value("about:blank"))
                    .andExpect(jsonPath("$.title").value("Bad Request"))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.detail").value("Request validation failed"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays"));
        }

        verify(holidayService, never()).create(any());
    }

    @Test
    void createHolidayWithMissingOrMalformedDateReturns400Problem() throws Exception {
        for (String body : List.of(
                "{\"name\":\"Republic Day\"}",
                "{\"date\":\"\",\"name\":\"Republic Day\"}",
                "{\"date\":\"26-01-2026\",\"name\":\"Republic Day\"}",
                "{\"date\":\"2026-13-45\",\"name\":\"Republic Day\"}")) {
            mockMvc.perform(post("/api/v1/hr/holidays")
                            .with(jwtWithRoles("HR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.detail").value("Request validation failed"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays"));
        }

        verify(holidayService, never()).create(any());
    }

    @Test
    void createHolidayWithMalformedJsonBodyReturns400Problem() throws Exception {
        mockMvc.perform(post("/api/v1/hr/holidays")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays"));

        verify(holidayService, never()).create(any());
    }

    @Test
    void createHolidayWithDuplicateDateReturns409ProblemWithHolidayDateAlreadyExistsDetail() throws Exception {
        when(holidayService.create(any(HolidayCreateRequest.class)))
                .thenThrow(new DuplicateHolidayDateException(LocalDate.of(2026, 1, 26)));

        mockMvc.perform(post("/api/v1/hr/holidays")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-26","name":"Duplicate Republic Day"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("Holiday date already exists"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays"));
    }

    @Test
    void createHolidayWithOtherIntegrityViolationReturns409Problem() throws Exception {
        String violation = "ERROR: violates check constraint \"holiday_name_check\"";
        DataIntegrityViolationException failure = new DataIntegrityViolationException(
                "could not execute statement [" + violation + "]",
                new RuntimeException(violation));
        when(holidayService.create(any(HolidayCreateRequest.class))).thenThrow(failure);

        ListAppender<ILoggingEvent> logs = attachLogCapture();
        try {
            mockMvc.perform(post("/api/v1/hr/holidays")
                            .with(jwtWithRoles("HR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"date":"2026-01-26","name":"Republic Day"}
                                    """))
                    .andExpect(status().isConflict())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.detail").value("Request conflicts with existing data"))
                    .andExpect(content().string(not(containsString("Holiday date already exists"))));
        } finally {
            detachLogCapture(logs);
        }

        List<ILoggingEvent> exceptionEvents = loggedThrowables(logs, "holiday_name_check");
        assertTrue(!exceptionEvents.isEmpty(),
                "expected the non-duplicate integrity violation to be logged with its exception");
        assertEquals(Level.ERROR, exceptionEvents.get(0).getLevel());
    }

    @Test
    void createHolidayWithUnsupportedMediaTypeReturns415Problem() throws Exception {
        mockMvc.perform(post("/api/v1/hr/holidays")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("date=2026-01-26&name=Republic Day"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Unsupported Media Type"))
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays"));

        verify(holidayService, never()).create(any());
    }

    @Test
    void createHolidayWithUnsupportedAcceptReturns406Problem() throws Exception {
        UUID createdId = UUID.fromString("00000000-0000-0000-0000-000000000111");
        when(holidayService.create(any(HolidayCreateRequest.class)))
                .thenReturn(new HolidayResponse(createdId, LocalDate.of(2026, 1, 26), "Republic Day"));

        mockMvc.perform(post("/api/v1/hr/holidays")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_XML)
                        .content("""
                                {"date":"2026-01-26","name":"Republic Day"}
                                """))
                .andExpect(status().isNotAcceptable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Not Acceptable"))
                .andExpect(jsonPath("$.status").value(406))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays"));
    }

    @Test
    void updateHolidayReturns200WithUpdatedBody() throws Exception {
        UUID holidayId = UUID.fromString("00000000-0000-0000-0000-000000000120");
        when(holidayService.update(eq(holidayId), any(HolidayUpdateRequest.class)))
                .thenReturn(new HolidayResponse(holidayId, LocalDate.of(2026, 1, 27), "Republic Day Holiday"));

        mockMvc.perform(put("/api/v1/hr/holidays/{holidayId}", holidayId)
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-27","name":"Republic Day Holiday"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(holidayId.toString()))
                .andExpect(jsonPath("$.date").value("2026-01-27"))
                .andExpect(jsonPath("$.name").value("Republic Day Holiday"));

        verify(holidayService).update(
                holidayId, new HolidayUpdateRequest(LocalDate.of(2026, 1, 27), "Republic Day Holiday"));
    }

    @Test
    void updateHolidayWithMissingOrBlankFieldsReturns400Problem() throws Exception {
        UUID holidayId = UUID.fromString("00000000-0000-0000-0000-000000000122");

        for (String body : List.of(
                "{\"date\":\"2026-01-26\"}",
                "{\"date\":\"2026-01-26\",\"name\":\" \"}",
                "{\"name\":\"Renamed\"}",
                "{\"date\":\"bad-date\",\"name\":\"Renamed\"}",
                "{not-json")) {
            mockMvc.perform(put("/api/v1/hr/holidays/{holidayId}", holidayId)
                            .with(jwtWithRoles("HR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.detail").value("Request validation failed"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays/" + holidayId));
        }

        verify(holidayService, never()).update(any(), any());
    }

    @Test
    void updateHolidayWithNonUuidIdReturns400Problem() throws Exception {
        mockMvc.perform(put("/api/v1/hr/holidays/{holidayId}", "not-a-uuid")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-26","name":"Republic Day"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays/not-a-uuid"));

        verify(holidayService, never()).update(any(), any());
    }

    @Test
    void updateHolidayWithUnknownIdReturns404Problem() throws Exception {
        UUID unknownId = UUID.fromString("00000000-0000-0000-0000-000000000199");
        when(holidayService.update(eq(unknownId), any(HolidayUpdateRequest.class)))
                .thenThrow(new HolidayNotFoundException(unknownId));

        mockMvc.perform(put("/api/v1/hr/holidays/{holidayId}", unknownId)
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-26","name":"Republic Day"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Holiday not found"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays/" + unknownId));
    }

    @Test
    void updateHolidayWithDuplicateDateReturns409Problem() throws Exception {
        UUID holidayId = UUID.fromString("00000000-0000-0000-0000-000000000121");
        when(holidayService.update(eq(holidayId), any(HolidayUpdateRequest.class)))
                .thenThrow(new DuplicateHolidayDateException(LocalDate.of(2026, 12, 25)));

        mockMvc.perform(put("/api/v1/hr/holidays/{holidayId}", holidayId)
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-12-25","name":"Christmas"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("Holiday date already exists"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays/" + holidayId));
    }

    @Test
    void deleteHolidayReturns204WithNoBody() throws Exception {
        UUID holidayId = UUID.fromString("00000000-0000-0000-0000-000000000130");

        mockMvc.perform(delete("/api/v1/hr/holidays/{holidayId}", holidayId).with(jwtWithRoles("HR")))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(holidayService).delete(holidayId);
    }

    @Test
    void deleteHolidayWithUnknownIdReturns404Problem() throws Exception {
        UUID unknownId = UUID.fromString("00000000-0000-0000-0000-000000000198");
        doThrow(new HolidayNotFoundException(unknownId)).when(holidayService).delete(unknownId);

        mockMvc.perform(delete("/api/v1/hr/holidays/{holidayId}", unknownId).with(jwtWithRoles("HR")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Holiday not found"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays/" + unknownId));
    }

    @Test
    void deleteHolidayWithNonUuidIdReturns400Problem() throws Exception {
        mockMvc.perform(delete("/api/v1/hr/holidays/{holidayId}", "not-a-uuid").with(jwtWithRoles("HR")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.instance").value("/api/v1/hr/holidays/not-a-uuid"));

        verify(holidayService, never()).delete(any());
    }

    @Test
    void unlistedHolidayPathsAndMethodsAreNotExposed() throws Exception {
        UUID holidayId = UUID.fromString("00000000-0000-0000-0000-000000000140");

        // GET /api/v1/holidays/{id} is not one of the four SDD §5 holiday endpoints.
        mockMvc.perform(get("/api/v1/holidays/{holidayId}", holidayId).with(jwtWithRoles("HR")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Access denied"))
                .andExpect(jsonPath("$.instance").value("/api/v1/holidays/" + holidayId))
                .andExpect(jsonPath("$.id").doesNotExist())
                .andExpect(jsonPath("$.date").doesNotExist());

        // POST /api/v1/holidays is not an exposed holiday write method either.
        mockMvc.perform(post("/api/v1/holidays")
                        .with(jwtWithRoles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2026-01-26","name":"Republic Day"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Access denied"))
                .andExpect(jsonPath("$.instance").value("/api/v1/holidays"))
                .andExpect(jsonPath("$[0]").doesNotExist());

        verifyNoInteractions(holidayService);
    }

    @Test
    void unexpectedFailureReturnsGeneric500ProblemWithoutLeakingDetails() throws Exception {
        RuntimeException failure = new RuntimeException("db-password=super-secret");
        when(holidayService.list(isNull())).thenThrow(failure);

        ListAppender<ILoggingEvent> logs = attachLogCapture();
        try {
            mockMvc.perform(get("/api/v1/holidays").with(jwtWithRoles("EMPLOYEE")))
                    .andExpect(status().isInternalServerError())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").value("about:blank"))
                    .andExpect(jsonPath("$.title").value("Internal Server Error"))
                    .andExpect(jsonPath("$.status").value(500))
                    .andExpect(jsonPath("$.detail").value("An unexpected error occurred"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/holidays"))
                    .andExpect(content().string(not(containsString("super-secret"))));
        } finally {
            detachLogCapture(logs);
        }

        List<ILoggingEvent> exceptionEvents = loggedThrowables(logs, "db-password=super-secret");
        assertEquals(1, exceptionEvents.size(),
                "expected the unexpected error to be logged exactly once with its exception");
        assertEquals(Level.ERROR, exceptionEvents.get(0).getLevel());
        assertEquals(RuntimeException.class.getName(),
                exceptionEvents.get(0).getThrowableProxy().getClassName());
    }
}
