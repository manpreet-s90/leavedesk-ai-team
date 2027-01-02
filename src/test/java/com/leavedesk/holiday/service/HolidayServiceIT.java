package com.leavedesk.holiday.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.leavedesk.holiday.api.HolidayCreateRequest;
import com.leavedesk.holiday.api.HolidayUpdateRequest;
import com.leavedesk.holiday.domain.DuplicateHolidayDateException;
import com.leavedesk.holiday.domain.Holiday;
import com.leavedesk.holiday.repository.HolidayRepository;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Constraint-race tests for SCRUM-6 (AC 2, 5, 13).
 *
 * <p>Each test runs without the default test transaction ({@code NOT_SUPPORTED}) so every
 * repository call commits or rolls back on its own: the failed race write rolls back in the
 * database, which lets the test read the stored row back and prove it is unchanged.
 */
@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class HolidayServiceIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private HolidayRepository holidayRepository;

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @BeforeEach
    void clearHolidays() {
        holidayRepository.deleteAll();
    }

    @Test
    void concurrentInsertViolatingUniqueDateConstraintStillReportsDuplicateDate() {
        LocalDate date = LocalDate.of(2026, 1, 26);
        holidayRepository.saveAndFlush(new Holiday(date, "Republic Day"));
        AtomicInteger precheckCalls = new AtomicInteger();
        HolidayRepository raceRepository = raceRepository("existsByDate", precheckCalls);
        HolidayService service = new HolidayService(raceRepository);

        DuplicateHolidayDateException conflict = assertThrows(DuplicateHolidayDateException.class,
                () -> service.create(new HolidayCreateRequest(date, "Duplicate Republic Day")));

        assertEquals(1, precheckCalls.get());
        assertEquals("Holiday date already exists: 2026-01-26", conflict.getMessage());
        assertInstanceOf(DataIntegrityViolationException.class, conflict.getCause());
        assertTrue(conflict.getCause().getMessage().contains("holiday_date_unique"),
                conflict.getCause().getMessage());

        List<Holiday> stored = holidayRepository.findAllByOrderByDateAsc();
        assertEquals(1, stored.size());
        assertEquals("Republic Day", stored.get(0).getName());
    }

    @Test
    void concurrentMoveViolatingUniqueDateConstraintStillReportsDuplicateDate() {
        Holiday republicDay = holidayRepository.saveAndFlush(
                new Holiday(LocalDate.of(2026, 1, 26), "Republic Day"));
        Holiday christmas = holidayRepository.saveAndFlush(
                new Holiday(LocalDate.of(2026, 12, 25), "Christmas"));
        UUID republicDayId = republicDay.getId();
        UUID christmasId = christmas.getId();
        AtomicInteger precheckCalls = new AtomicInteger();
        HolidayRepository raceRepository = raceRepository("existsByDateAndIdNot", precheckCalls);
        HolidayService service = new HolidayService(raceRepository);

        DuplicateHolidayDateException conflict = assertThrows(DuplicateHolidayDateException.class,
                () -> service.update(republicDayId,
                        new HolidayUpdateRequest(LocalDate.of(2026, 12, 25), "Moved Republic Day")));

        assertEquals(1, precheckCalls.get());
        assertEquals("Holiday date already exists: 2026-12-25", conflict.getMessage());
        assertInstanceOf(DataIntegrityViolationException.class, conflict.getCause());
        assertTrue(conflict.getCause().getMessage().contains("holiday_date_unique"),
                conflict.getCause().getMessage());

        Holiday stored = holidayRepository.findById(republicDayId).orElseThrow();
        assertEquals(LocalDate.of(2026, 1, 26), stored.getDate());
        assertEquals("Republic Day", stored.getName());
        Holiday other = holidayRepository.findById(christmasId).orElseThrow();
        assertEquals(LocalDate.of(2026, 12, 25), other.getDate());
        assertEquals("Christmas", other.getName());
        assertEquals(2, holidayRepository.findAllByOrderByDateAsc().size());
    }

    /**
     * Delegates to the real repository, but fakes a false duplicate-date pre-check so the
     * subsequent {@code saveAndFlush} races a concurrently committed holiday into the
     * {@code holiday_date_unique} constraint.
     */
    private HolidayRepository raceRepository(String precheckMethod, AtomicInteger precheckCalls) {
        return (HolidayRepository) Proxy.newProxyInstance(
                HolidayRepository.class.getClassLoader(),
                new Class<?>[] {HolidayRepository.class},
                (proxy, method, args) -> {
                    if (precheckMethod.equals(method.getName())) {
                        precheckCalls.incrementAndGet();
                        return false;
                    }
                    try {
                        return method.invoke(holidayRepository, args);
                    } catch (InvocationTargetException ex) {
                        throw ex.getCause();
                    }
                });
    }
}
