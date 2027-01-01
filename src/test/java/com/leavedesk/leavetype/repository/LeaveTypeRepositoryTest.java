package com.leavedesk.leavetype.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.leavedesk.leavetype.domain.LeaveType;
import jakarta.persistence.EntityManager;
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

@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LeaveTypeRepositoryTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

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
    void flywayBootstrapSeedsActiveCasualSickAndEarnedWithoutDuplicates() {
        List<LeaveType> types = leaveTypeRepository.findAllByOrderByCodeAsc();

        assertEquals(3, types.size());
        assertIterableEquals(List.of("CASUAL", "EARNED", "SICK"),
                types.stream().map(LeaveType::getCode).toList());
        assertIterableEquals(List.of("Casual Leave", "Earned Leave", "Sick Leave"),
                types.stream().map(LeaveType::getName).toList());
        assertTrue(types.stream().allMatch(LeaveType::isActive));
        assertEquals(UUID.fromString("11111111-1111-4111-8111-111111111111"), types.get(0).getId());
        assertEquals(UUID.fromString("33333333-3333-4333-8333-333333333333"), types.get(1).getId());
        assertEquals(UUID.fromString("22222222-2222-4222-8222-222222222222"), types.get(2).getId());

        assertTrue(leaveTypeRepository.existsByCodeIgnoreCase("casual"));
        assertEquals("SICK", leaveTypeRepository.findByCodeIgnoreCase("sick")
                .orElseThrow().getCode());
    }

    @Test
    void uniqueCodeConstraintRejectsDuplicateInsertIgnoringCase() {
        leaveTypeRepository.saveAndFlush(new LeaveType("STUDY", "Study Leave", true));
        assertTrue(leaveTypeRepository.existsByCodeIgnoreCase("study"));

        assertThrows(DataIntegrityViolationException.class, () ->
                leaveTypeRepository.saveAndFlush(new LeaveType("study", "Duplicate Study Leave", true)));
    }

    @Test
    void nameAndActiveUpdatePersistsWithUnchangedCode() {
        LeaveType casual = leaveTypeRepository.findByCodeIgnoreCase("casual").orElseThrow();
        UUID id = casual.getId();

        casual.setName("Personal Leave");
        casual.setActive(false);
        leaveTypeRepository.saveAndFlush(casual);
        entityManager.clear();

        LeaveType reloaded = leaveTypeRepository.findById(id).orElseThrow();
        assertEquals("CASUAL", reloaded.getCode());
        assertEquals("Personal Leave", reloaded.getName());
        assertEquals(false, reloaded.isActive());
        assertEquals(3, leaveTypeRepository.findAllByOrderByCodeAsc().size());
    }

    @Test
    void unknownLeaveTypeIdReturnsEmpty() {
        assertTrue(leaveTypeRepository.findById(UUID.randomUUID()).isEmpty());
    }

    @Test
    void flywayMigrationsDoNotDeleteSeededLeaveTypes() {
        flyway.migrate();

        leaveTypeRepository.saveAndFlush(new LeaveType("COMPANY", "Company Leave", true));
        flyway.migrate();

        List<LeaveType> types = leaveTypeRepository.findAllByOrderByCodeAsc();
        assertEquals(4, types.size());
        assertIterableEquals(List.of("CASUAL", "COMPANY", "EARNED", "SICK"),
                types.stream().map(LeaveType::getCode).toList());
        assertTrue(types.stream().allMatch(LeaveType::isActive));
    }
}
