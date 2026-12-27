package com.leavedesk.leavetype.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.leavedesk.leavetype.api.LeaveTypeCreateRequest;
import com.leavedesk.leavetype.api.LeaveTypeResponse;
import com.leavedesk.leavetype.api.LeaveTypeUpdateRequest;
import com.leavedesk.leavetype.domain.DuplicateLeaveTypeCodeException;
import com.leavedesk.leavetype.domain.LeaveType;
import com.leavedesk.leavetype.domain.LeaveTypeCodeImmutableException;
import com.leavedesk.leavetype.domain.LeaveTypeNotFoundException;
import com.leavedesk.leavetype.repository.LeaveTypeRepository;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class LeaveTypeServiceTest {

    @Mock
    private LeaveTypeRepository leaveTypeRepository;

    private LeaveTypeService service() {
        return new LeaveTypeService(leaveTypeRepository);
    }

    @Test
    void listReturnsConfiguredLeaveTypes() {
        UUID casualId = UUID.randomUUID();
        UUID earnedId = UUID.randomUUID();
        UUID sickId = UUID.randomUUID();
        when(leaveTypeRepository.findAllByOrderByCodeAsc()).thenReturn(List.of(
                new LeaveType(casualId, "CASUAL", "Casual Leave", true),
                new LeaveType(earnedId, "EARNED", "Earned Leave", false),
                new LeaveType(sickId, "SICK", "Sick Leave", true)));

        List<LeaveTypeResponse> result = service().list();

        assertIterableEquals(List.of(
                new LeaveTypeResponse(casualId, "CASUAL", "Casual Leave", true),
                new LeaveTypeResponse(earnedId, "EARNED", "Earned Leave", false),
                new LeaveTypeResponse(sickId, "SICK", "Sick Leave", true)), result);
    }

    @Test
    void createSavesLeaveTypeWithUniqueCode() {
        UUID generatedId = UUID.randomUUID();
        when(leaveTypeRepository.existsByCodeIgnoreCase("COMPANY")).thenReturn(false);
        when(leaveTypeRepository.saveAndFlush(any(LeaveType.class))).thenAnswer(invocation -> {
            LeaveType toSave = invocation.getArgument(0);
            return new LeaveType(generatedId, toSave.getCode(), toSave.getName(), toSave.isActive());
        });

        LeaveTypeResponse created = service().create(
                new LeaveTypeCreateRequest("COMPANY", "Company Leave", true));

        assertEquals(new LeaveTypeResponse(generatedId, "COMPANY", "Company Leave", true), created);
        ArgumentCaptor<LeaveType> captor = ArgumentCaptor.forClass(LeaveType.class);
        verify(leaveTypeRepository).saveAndFlush(captor.capture());
        assertEquals("COMPANY", captor.getValue().getCode());
        assertEquals("Company Leave", captor.getValue().getName());
        assertEquals(true, captor.getValue().isActive());
    }

    @Test
    void createDefaultsActiveToTrueWhenOmitted() {
        UUID generatedId = UUID.randomUUID();
        when(leaveTypeRepository.existsByCodeIgnoreCase("PARENTAL")).thenReturn(false);
        when(leaveTypeRepository.saveAndFlush(any(LeaveType.class))).thenAnswer(invocation -> {
            LeaveType toSave = invocation.getArgument(0);
            return new LeaveType(generatedId, toSave.getCode(), toSave.getName(), toSave.isActive());
        });

        LeaveTypeResponse created = service().create(
                new LeaveTypeCreateRequest("PARENTAL", "Parental Leave", null));

        assertEquals(true, created.active());
        ArgumentCaptor<LeaveType> captor = ArgumentCaptor.forClass(LeaveType.class);
        verify(leaveTypeRepository).saveAndFlush(captor.capture());
        assertEquals(true, captor.getValue().isActive());
        assertEquals("PARENTAL", captor.getValue().getCode());
    }

    @Test
    void createRejectsDuplicateCodeIgnoringCaseWithConflict() {
        when(leaveTypeRepository.existsByCodeIgnoreCase("CASUAL")).thenReturn(true);

        assertThrows(DuplicateLeaveTypeCodeException.class,
                () -> service().create(new LeaveTypeCreateRequest("CASUAL", "Casual Leave", null)));
        verify(leaveTypeRepository, never()).saveAndFlush(any());

        // A concurrent insert can win the case-insensitive unique index before flush.
        String violation = "ERROR: duplicate key value violates unique constraint \"leave_type_code_upper_idx\"";
        DataIntegrityViolationException uniqueViolation = constraintViolation(
                "leave_type_code_upper_idx", violation, "23505");
        when(leaveTypeRepository.existsByCodeIgnoreCase("SICK")).thenReturn(false);
        when(leaveTypeRepository.saveAndFlush(any(LeaveType.class))).thenThrow(uniqueViolation);

        DuplicateLeaveTypeCodeException conflict = assertThrows(DuplicateLeaveTypeCodeException.class,
                () -> service().create(new LeaveTypeCreateRequest("SICK", "Sick Leave", null)));
        assertSame(uniqueViolation, conflict.getCause());
    }

    @Test
    void createDoesNotTranslateOtherIntegrityViolationToDuplicateCode() {
        String violation = "ERROR: violates check constraint \"leave_type_name_check\"";
        DataIntegrityViolationException otherViolation = constraintViolation(
                "leave_type_name_check", violation, "23514");
        when(leaveTypeRepository.existsByCodeIgnoreCase("SICK")).thenReturn(false);
        when(leaveTypeRepository.saveAndFlush(any(LeaveType.class))).thenThrow(otherViolation);

        DataIntegrityViolationException thrown = assertThrows(DataIntegrityViolationException.class,
                () -> service().create(new LeaveTypeCreateRequest("SICK", "Sick Leave", null)));
        assertSame(otherViolation, thrown);
    }

    @Test
    void createDoesNotTreatUserTextMentioningIndexNameAsDuplicateCode() {
        String violation = "ERROR: violates check constraint \"leave_type_name_check\" "
                + "Detail: Failing row contains (SICK, blocked leave_type_code_upper_idx, t)";
        DataIntegrityViolationException otherViolation = constraintViolation(
                "leave_type_name_check", violation, "23514");
        when(leaveTypeRepository.existsByCodeIgnoreCase("SICK")).thenReturn(false);
        when(leaveTypeRepository.saveAndFlush(any(LeaveType.class))).thenThrow(otherViolation);

        DataIntegrityViolationException thrown = assertThrows(DataIntegrityViolationException.class,
                () -> service().create(new LeaveTypeCreateRequest(
                        "SICK", "blocked leave_type_code_upper_idx", null)));
        assertSame(otherViolation, thrown);
    }

    private static DataIntegrityViolationException constraintViolation(
            String constraintName, String message, String sqlState) {
        return new DataIntegrityViolationException(
                "could not execute statement [" + message + "]",
                new ConstraintViolationException(
                        "could not execute statement", new SQLException(message, sqlState), constraintName));
    }

    @Test
    void updateChangesNameAndActiveKeepingCode() {
        UUID id = UUID.randomUUID();
        LeaveType existing = new LeaveType(id, "CASUAL", "Casual Leave", true);
        when(leaveTypeRepository.findById(id)).thenReturn(Optional.of(existing));
        when(leaveTypeRepository.save(any(LeaveType.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LeaveTypeResponse updated = service().update(
                id, new LeaveTypeUpdateRequest("casual", "Personal Leave", false));

        assertEquals(new LeaveTypeResponse(id, "CASUAL", "Personal Leave", false), updated);
        assertEquals("CASUAL", existing.getCode());
        assertEquals("Personal Leave", existing.getName());
        assertEquals(false, existing.isActive());
    }

    @Test
    void updateRejectsCodeChangeIgnoringCaseWithBadRequest() {
        UUID id = UUID.randomUUID();
        LeaveType existing = new LeaveType(id, "CASUAL", "Casual Leave", true);
        when(leaveTypeRepository.findById(id)).thenReturn(Optional.of(existing));

        assertThrows(LeaveTypeCodeImmutableException.class,
                () -> service().update(id, new LeaveTypeUpdateRequest("sick", "New Name", true)));

        verify(leaveTypeRepository, never()).save(any());
        assertEquals("CASUAL", existing.getCode());
        assertEquals("Casual Leave", existing.getName());
        assertEquals(true, existing.isActive());
    }

    @Test
    void updateRejectsUnknownIdWithNotFound() {
        UUID unknownId = UUID.randomUUID();
        when(leaveTypeRepository.findById(unknownId)).thenReturn(Optional.empty());

        assertThrows(LeaveTypeNotFoundException.class,
                () -> service().update(unknownId, new LeaveTypeUpdateRequest(null, "New Name", true)));

        verify(leaveTypeRepository, never()).save(any());
    }
}
