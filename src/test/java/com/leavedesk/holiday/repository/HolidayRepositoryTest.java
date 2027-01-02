package com.leavedesk.holiday.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.leavedesk.holiday.domain.Holiday;
import com.leavedesk.leavetype.domain.LeaveType;
import com.leavedesk.leavetype.repository.LeaveTypeRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** PostgreSQL repository tests for the SCRUM-6 holiday table (AC 1, 2, 3, 8, 9, 10, 12, 13, 14). */
@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class HolidayRepositoryTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private HolidayRepository holidayRepository;

    @Autowired
    private LeaveTypeRepository leaveTypeRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Flyway flyway;

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void flywayV3CreatesEmptyHolidayTableWithoutSeedingHolidays() {
        assertTrue(holidayRepository.findAll().isEmpty());

        List<String> appliedVersions = Arrays.stream(flyway.info().applied())
                .map(info -> info.getVersion().getVersion())
                .toList();
        assertTrue(appliedVersions.contains("3"),
                "expected V3__create_holiday to be applied, got " + appliedVersions);
        assertTrue(appliedVersions.stream().noneMatch(version -> Integer.parseInt(version) > 3),
                "expected no seed migration after V3, got " + appliedVersions);
    }

    @Test
    void existingLeaveTypeSeedRemainsIntactAfterHolidayMigration() {
        List<LeaveType> types = leaveTypeRepository.findAllByOrderByCodeAsc();

        assertEquals(3, types.size());
        assertIterableEquals(List.of("CASUAL", "EARNED", "SICK"),
                types.stream().map(LeaveType::getCode).toList());
        assertIterableEquals(List.of("Casual Leave", "Earned Leave", "Sick Leave"),
                types.stream().map(LeaveType::getName).toList());
        assertTrue(types.stream().allMatch(LeaveType::isActive));
    }

    @Test
    void uniqueDateConstraintRejectsDuplicateHolidayDate() {
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(2026, 1, 26), "Republic Day"));

        DataIntegrityViolationException violation = assertThrows(DataIntegrityViolationException.class, () ->
                holidayRepository.saveAndFlush(
                        new Holiday(LocalDate.of(2026, 1, 26), "Duplicate Republic Day")));

        assertTrue(violation.getMostSpecificCause().getMessage().contains("holiday_date_unique"),
                violation.getMostSpecificCause().getMessage());
    }

    @Test
    void findAllByOrderByDateAscReturnsHolidaysInAscendingDateOrder() {
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(2026, 12, 25), "Christmas"));
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(2026, 1, 26), "Republic Day"));
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(2026, 8, 15), "Independence Day"));
        entityManager.clear();

        List<Holiday> holidays = holidayRepository.findAllByOrderByDateAsc();

        assertIterableEquals(
                List.of(LocalDate.of(2026, 1, 26), LocalDate.of(2026, 8, 15), LocalDate.of(2026, 12, 25)),
                holidays.stream().map(Holiday::getDate).toList());
        assertIterableEquals(
                List.of("Republic Day", "Independence Day", "Christmas"),
                holidays.stream().map(Holiday::getName).toList());
    }

    @Test
    void findByDateBetweenOrderByDateAscFiltersInclusivelyAtYearBoundaries() {
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(2025, 12, 31), "New Year's Eve 2025"));
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(2026, 1, 1), "New Year's Day"));
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(2026, 8, 15), "Independence Day"));
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(2026, 12, 31), "New Year's Eve"));
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(2027, 1, 1), "New Year's Day 2027"));
        // AC 13: a four-digit year boundary is stored and read back without restriction.
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(1, 1, 1), "Year One"));
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(9999, 12, 31), "Last Day Of 9999"));
        entityManager.clear();

        List<Holiday> in2026 = holidayRepository.findByDateBetweenOrderByDateAsc(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

        assertIterableEquals(
                List.of(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 8, 15), LocalDate.of(2026, 12, 31)),
                in2026.stream().map(Holiday::getDate).toList());

        List<Holiday> inYearOne = holidayRepository.findByDateBetweenOrderByDateAsc(
                LocalDate.of(1, 1, 1), LocalDate.of(1, 12, 31));
        assertIterableEquals(List.of("Year One"), inYearOne.stream().map(Holiday::getName).toList());

        List<Holiday> inYear9999 = holidayRepository.findByDateBetweenOrderByDateAsc(
                LocalDate.of(9999, 1, 1), LocalDate.of(9999, 12, 31));
        assertIterableEquals(List.of("Last Day Of 9999"),
                inYear9999.stream().map(Holiday::getName).toList());
    }

    @Test
    void existsByDateAndExistsByDateAndIdNotDistinguishOwnAndOtherHolidays() {
        Holiday republicDay = holidayRepository.saveAndFlush(
                new Holiday(LocalDate.of(2026, 1, 26), "Republic Day"));
        holidayRepository.saveAndFlush(new Holiday(LocalDate.of(2026, 12, 25), "Christmas"));
        entityManager.clear();

        assertTrue(holidayRepository.existsByDate(LocalDate.of(2026, 1, 26)));
        assertFalse(holidayRepository.existsByDate(LocalDate.of(2026, 3, 8)));
        // Re-sending a holiday's own current date is never a conflict (AC 4).
        assertFalse(holidayRepository.existsByDateAndIdNot(LocalDate.of(2026, 1, 26), republicDay.getId()));
        assertTrue(holidayRepository.existsByDateAndIdNot(LocalDate.of(2026, 12, 25), republicDay.getId()));
        assertFalse(holidayRepository.existsByDateAndIdNot(LocalDate.of(2026, 3, 8), republicDay.getId()));
    }

    @Test
    void deleteRemovesHolidayRowAndUnknownIdReturnsEmpty() {
        Holiday toRemove = holidayRepository.saveAndFlush(
                new Holiday(LocalDate.of(2026, 1, 26), "Republic Day"));
        Holiday toKeep = holidayRepository.saveAndFlush(
                new Holiday(LocalDate.of(2026, 12, 25), "Christmas"));

        holidayRepository.delete(toRemove);
        holidayRepository.flush();
        entityManager.clear();

        assertTrue(holidayRepository.findById(toRemove.getId()).isEmpty());
        assertTrue(holidayRepository.findById(UUID.randomUUID()).isEmpty());
        assertEquals("Christmas", holidayRepository.findById(toKeep.getId()).orElseThrow().getName());
        assertIterableEquals(List.of(toKeep.getId()),
                holidayRepository.findAllByOrderByDateAsc().stream().map(Holiday::getId).toList());
    }

    @Test
    void holidayWritesLeaveLeaveTypeDataUnchanged() {
        List<String> leaveTypesBefore = leaveTypeSnapshot();
        assertEquals(3, leaveTypesBefore.size());

        Holiday holiday = holidayRepository.saveAndFlush(
                new Holiday(LocalDate.of(2026, 1, 26), "Republic Day"));
        holiday.setDate(LocalDate.of(2026, 1, 27));
        holiday.setName("Republic Day Holiday");
        holiday = holidayRepository.saveAndFlush(holiday);
        holidayRepository.delete(holiday);
        holidayRepository.flush();
        entityManager.clear();

        assertEquals(leaveTypesBefore, leaveTypeSnapshot());
        assertTrue(holidayRepository.findAll().isEmpty());
    }

    private List<String> leaveTypeSnapshot() {
        return leaveTypeRepository.findAllByOrderByCodeAsc().stream()
                .map(type -> type.getId() + "|" + type.getCode() + "|" + type.getName()
                        + "|" + type.isActive())
                .toList();
    }
}
