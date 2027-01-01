package com.leavedesk.leavetype.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.leavedesk.leavetype.api.LeaveTypeCreateRequest;
import com.leavedesk.leavetype.domain.DuplicateLeaveTypeCodeException;
import com.leavedesk.leavetype.repository.LeaveTypeRepository;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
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
class LeaveTypeServiceIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private LeaveTypeRepository leaveTypeRepository;

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void concurrentInsertViolatingUniqueIndexStillReportsCodeAlreadyExists() {
        assertTrue(leaveTypeRepository.existsByCodeIgnoreCase("CASUAL"));
        AtomicInteger precheckCalls = new AtomicInteger();
        LeaveTypeRepository raceRepository = (LeaveTypeRepository) Proxy.newProxyInstance(
                LeaveTypeRepository.class.getClassLoader(),
                new Class<?>[] {LeaveTypeRepository.class},
                (proxy, method, args) -> {
                    if ("existsByCodeIgnoreCase".equals(method.getName())) {
                        precheckCalls.incrementAndGet();
                        return false;
                    }
                    try {
                        return method.invoke(leaveTypeRepository, args);
                    } catch (InvocationTargetException ex) {
                        throw ex.getCause();
                    }
                });
        LeaveTypeService service = new LeaveTypeService(raceRepository);

        DuplicateLeaveTypeCodeException conflict = assertThrows(DuplicateLeaveTypeCodeException.class,
                () -> service.create(new LeaveTypeCreateRequest("CASUAL", "Duplicate Casual", true)));

        assertEquals(1, precheckCalls.get());
        assertEquals("Leave type code already exists: CASUAL", conflict.getMessage());
        assertInstanceOf(DataIntegrityViolationException.class, conflict.getCause());
        assertTrue(conflict.getCause().getMessage().contains("leave_type_code_upper_idx"),
                conflict.getCause().getMessage());
    }
}
