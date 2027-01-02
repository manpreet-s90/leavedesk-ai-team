package com.leavedesk.holiday.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.leavedesk.holiday.api.HolidayCreateRequest;
import com.leavedesk.holiday.api.HolidayResponse;
import com.leavedesk.holiday.api.HolidayUpdateRequest;
import com.leavedesk.holiday.domain.DuplicateHolidayDateException;
import com.leavedesk.holiday.domain.Holiday;
import com.leavedesk.holiday.domain.HolidayNotFoundException;
import com.leavedesk.holiday.repository.HolidayRepository;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

/** Unit tests for SCRUM-6 holiday maintenance (AC 1–5, 7–10, 12–14 and the design §7 lookup). */
@ExtendWith(MockitoExtension.class)
class HolidayServiceTest {

    @Mock
    private HolidayRepository holidayRepository;

    private HolidayService service() {
        return new HolidayService(holidayRepository);
    }

    @Test
    void listReturnsAllHolidaysOrderedByDate() {
        UUID republicDayId = UUID.randomUUID();
        UUID independenceDayId = UUID.randomUUID();
        UUID christmasId = UUID.randomUUID();
        when(holidayRepository.findAllByOrderByDateAsc()).thenReturn(List.of(
                new Holiday(republicDayId, LocalDate.of(2026, 1, 26), "Republic Day"),
                new Holiday(independenceDayId, LocalDate.of(2026, 8, 15), "Independence Day"),
                new Holiday(christmasId, LocalDate.of(2026, 12, 25), "Christmas")));

        List<HolidayResponse> result = service().list(null);

        assertIterableEquals(List.of(
                new HolidayResponse(republicDayId, LocalDate.of(2026, 1, 26), "Republic Day"),
                new HolidayResponse(independenceDayId, LocalDate.of(2026, 8, 15), "Independence Day"),
                new HolidayResponse(christmasId, LocalDate.of(2026, 12, 25), "Christmas")), result);
        verify(holidayRepository, never()).findByDateBetweenOrderByDateAsc(any(), any());
    }

    @Test
    void listWithYearQueriesInclusiveCalendarYearRange() {
        LocalDate yearStart = LocalDate.of(2026, 1, 1);
        LocalDate yearEnd = LocalDate.of(2026, 12, 31);
        UUID newYearId = UUID.randomUUID();
        UUID eveId = UUID.randomUUID();
        when(holidayRepository.findByDateBetweenOrderByDateAsc(yearStart, yearEnd)).thenReturn(List.of(
                new Holiday(newYearId, yearStart, "New Year's Day"),
                new Holiday(eveId, yearEnd, "New Year's Eve")));

        List<HolidayResponse> result = service().list(2026);

        assertIterableEquals(List.of(
                new HolidayResponse(newYearId, yearStart, "New Year's Day"),
                new HolidayResponse(eveId, yearEnd, "New Year's Eve")), result);
        verify(holidayRepository).findByDateBetweenOrderByDateAsc(yearStart, yearEnd);
        verify(holidayRepository, never()).findAllByOrderByDateAsc();
    }

    @Test
    void listWithValidYearAndNoHolidaysReturnsEmptyList() {
        when(holidayRepository.findByDateBetweenOrderByDateAsc(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))).thenReturn(List.of());

        List<HolidayResponse> result = service().list(2026);

        assertTrue(result.isEmpty());
        verify(holidayRepository).findByDateBetweenOrderByDateAsc(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
    }

    @Test
    void listMapsHolidayFieldsToResponse() {
        UUID id = UUID.fromString("00000000-0000-0000-0000-000000000101");
        when(holidayRepository.findAllByOrderByDateAsc())
                .thenReturn(List.of(new Holiday(id, LocalDate.of(2026, 1, 26), "Republic Day")));

        List<HolidayResponse> result = service().list(null);

        assertEquals(1, result.size());
        assertEquals(new HolidayResponse(id, LocalDate.of(2026, 1, 26), "Republic Day"), result.get(0));
    }

    @Test
    void createSavesHolidayWithDateAndName() {
        LocalDate date = LocalDate.of(2026, 1, 26);
        UUID generatedId = UUID.randomUUID();
        when(holidayRepository.existsByDate(date)).thenReturn(false);
        when(holidayRepository.saveAndFlush(any(Holiday.class))).thenAnswer(invocation -> {
            Holiday toSave = invocation.getArgument(0);
            return new Holiday(generatedId, toSave.getDate(), toSave.getName());
        });

        HolidayResponse created = service().create(new HolidayCreateRequest(date, "Republic Day"));

        assertEquals(new HolidayResponse(generatedId, date, "Republic Day"), created);
        ArgumentCaptor<Holiday> captor = ArgumentCaptor.forClass(Holiday.class);
        verify(holidayRepository).existsByDate(date);
        verify(holidayRepository).saveAndFlush(captor.capture());
        assertEquals(date, captor.getValue().getDate());
        assertEquals("Republic Day", captor.getValue().getName());
        // AC 14: the holiday service touches only HolidayRepository.
        verifyNoMoreInteractions(holidayRepository);
    }

    @Test
    void createRejectsDuplicateDateWithConflictWithoutSaving() {
        LocalDate date = LocalDate.of(2026, 1, 26);
        when(holidayRepository.existsByDate(date)).thenReturn(true);

        DuplicateHolidayDateException conflict = assertThrows(DuplicateHolidayDateException.class,
                () -> service().create(new HolidayCreateRequest(date, "Duplicate Republic Day")));

        assertEquals("Holiday date already exists: 2026-01-26", conflict.getMessage());
        verify(holidayRepository, never()).saveAndFlush(any());
    }

    @Test
    void createTranslatesUniqueConstraintRaceToDuplicateDateConflict() {
        LocalDate date = LocalDate.of(2026, 1, 26);
        String violation = "ERROR: duplicate key value violates unique constraint \"holiday_date_unique\"";
        DataIntegrityViolationException uniqueViolation = constraintViolation(
                "holiday_date_unique", violation, "23505");
        when(holidayRepository.existsByDate(date)).thenReturn(false);
        when(holidayRepository.saveAndFlush(any(Holiday.class))).thenThrow(uniqueViolation);

        DuplicateHolidayDateException conflict = assertThrows(DuplicateHolidayDateException.class,
                () -> service().create(new HolidayCreateRequest(date, "Republic Day")));

        assertEquals("Holiday date already exists: 2026-01-26", conflict.getMessage());
        assertSame(uniqueViolation, conflict.getCause());
        verify(holidayRepository).existsByDate(date);
    }

    @Test
    void createDoesNotTranslateOtherIntegrityViolationToDuplicateDate() {
        LocalDate date = LocalDate.of(2026, 1, 26);
        String violation = "ERROR: violates check constraint \"holiday_name_check\"";
        DataIntegrityViolationException otherViolation = constraintViolation(
                "holiday_name_check", violation, "23514");
        when(holidayRepository.existsByDate(date)).thenReturn(false);
        when(holidayRepository.saveAndFlush(any(Holiday.class))).thenThrow(otherViolation);

        DataIntegrityViolationException thrown = assertThrows(DataIntegrityViolationException.class,
                () -> service().create(new HolidayCreateRequest(date, "Republic Day")));

        assertSame(otherViolation, thrown);
    }

    @Test
    void updateReplacesDateAndName() {
        UUID id = UUID.randomUUID();
        Holiday existing = new Holiday(id, LocalDate.of(2026, 1, 26), "Republic Day");
        LocalDate newDate = LocalDate.of(2026, 1, 27);
        when(holidayRepository.findById(id)).thenReturn(Optional.of(existing));
        when(holidayRepository.existsByDateAndIdNot(newDate, id)).thenReturn(false);
        when(holidayRepository.saveAndFlush(any(Holiday.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        HolidayResponse updated = service().update(
                id, new HolidayUpdateRequest(newDate, "Republic Day Holiday"));

        assertEquals(new HolidayResponse(id, newDate, "Republic Day Holiday"), updated);
        assertEquals(newDate, existing.getDate());
        assertEquals("Republic Day Holiday", existing.getName());
        verify(holidayRepository).findById(id);
        verify(holidayRepository).existsByDateAndIdNot(newDate, id);
        verify(holidayRepository).saveAndFlush(existing);
    }

    @Test
    void updateKeepingOwnCurrentDateSucceedsWithoutSelfConflict() {
        UUID id = UUID.randomUUID();
        LocalDate ownDate = LocalDate.of(2026, 1, 26);
        Holiday existing = new Holiday(id, ownDate, "Republic Day");
        when(holidayRepository.findById(id)).thenReturn(Optional.of(existing));
        when(holidayRepository.saveAndFlush(any(Holiday.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        HolidayResponse updated = service().update(
                id, new HolidayUpdateRequest(ownDate, "Republic Day (observed)"));

        assertEquals(new HolidayResponse(id, ownDate, "Republic Day (observed)"), updated);
        assertEquals(ownDate, existing.getDate());
        assertEquals("Republic Day (observed)", existing.getName());
        verify(holidayRepository, never()).existsByDateAndIdNot(any(), any());
    }

    @Test
    void updateMovingToAnotherHolidaysDateRejectsWithConflictAndLeavesHolidayUnchanged() {
        UUID id = UUID.randomUUID();
        LocalDate originalDate = LocalDate.of(2026, 1, 26);
        LocalDate otherHolidaysDate = LocalDate.of(2026, 12, 25);
        Holiday existing = new Holiday(id, originalDate, "Republic Day");
        when(holidayRepository.findById(id)).thenReturn(Optional.of(existing));
        when(holidayRepository.existsByDateAndIdNot(otherHolidaysDate, id)).thenReturn(true);

        DuplicateHolidayDateException conflict = assertThrows(DuplicateHolidayDateException.class,
                () -> service().update(
                        id, new HolidayUpdateRequest(otherHolidaysDate, "Christmas")));

        assertEquals("Holiday date already exists: 2026-12-25", conflict.getMessage());
        assertEquals(originalDate, existing.getDate());
        assertEquals("Republic Day", existing.getName());
        verify(holidayRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateTranslatesUniqueConstraintRaceToDuplicateDateConflict() {
        UUID id = UUID.randomUUID();
        LocalDate otherHolidaysDate = LocalDate.of(2026, 12, 25);
        Holiday existing = new Holiday(id, LocalDate.of(2026, 1, 26), "Republic Day");
        String violation = "ERROR: duplicate key value violates unique constraint \"holiday_date_unique\"";
        DataIntegrityViolationException uniqueViolation = constraintViolation(
                "holiday_date_unique", violation, "23505");
        when(holidayRepository.findById(id)).thenReturn(Optional.of(existing));
        when(holidayRepository.existsByDateAndIdNot(otherHolidaysDate, id)).thenReturn(false);
        when(holidayRepository.saveAndFlush(any(Holiday.class))).thenThrow(uniqueViolation);

        DuplicateHolidayDateException conflict = assertThrows(DuplicateHolidayDateException.class,
                () -> service().update(
                        id, new HolidayUpdateRequest(otherHolidaysDate, "Christmas")));

        assertEquals("Holiday date already exists: 2026-12-25", conflict.getMessage());
        assertSame(uniqueViolation, conflict.getCause());
        verify(holidayRepository).existsByDateAndIdNot(otherHolidaysDate, id);
    }

    @Test
    void updateRejectsUnknownIdWithNotFoundWithoutSaving() {
        UUID unknownId = UUID.randomUUID();
        when(holidayRepository.findById(unknownId)).thenReturn(Optional.empty());

        HolidayNotFoundException notFound = assertThrows(HolidayNotFoundException.class,
                () -> service().update(
                        unknownId, new HolidayUpdateRequest(LocalDate.of(2026, 1, 26), "Any Holiday")));

        assertEquals("Holiday not found: " + unknownId, notFound.getMessage());
        verify(holidayRepository, never()).existsByDateAndIdNot(any(), any());
        verify(holidayRepository, never()).saveAndFlush(any());
    }

    @Test
    void deleteRemovesExistingHoliday() {
        UUID id = UUID.randomUUID();
        Holiday existing = new Holiday(id, LocalDate.of(2026, 1, 26), "Republic Day");
        when(holidayRepository.findById(id)).thenReturn(Optional.of(existing));

        service().delete(id);

        verify(holidayRepository).findById(id);
        verify(holidayRepository).delete(existing);
        verifyNoMoreInteractions(holidayRepository);
    }

    @Test
    void deleteRejectsUnknownIdWithNotFound() {
        UUID unknownId = UUID.randomUUID();
        when(holidayRepository.findById(unknownId)).thenReturn(Optional.empty());

        HolidayNotFoundException notFound = assertThrows(HolidayNotFoundException.class,
                () -> service().delete(unknownId));

        assertEquals("Holiday not found: " + unknownId, notFound.getMessage());
        verify(holidayRepository, never()).delete(any());
    }

    @Test
    void findHolidayDatesBetweenReturnsHolidayDatesInInclusiveRange() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 12, 31);
        when(holidayRepository.findByDateBetweenOrderByDateAsc(start, end)).thenReturn(List.of(
                new Holiday(UUID.randomUUID(), start, "New Year's Day"),
                new Holiday(UUID.randomUUID(), LocalDate.of(2026, 8, 15), "Independence Day"),
                new Holiday(UUID.randomUUID(), end, "New Year's Eve")));

        Set<LocalDate> holidayDates = service().findHolidayDatesBetween(start, end);

        assertEquals(Set.of(start, LocalDate.of(2026, 8, 15), end), holidayDates);
        assertEquals(3, holidayDates.size());
        verify(holidayRepository).findByDateBetweenOrderByDateAsc(start, end);
    }

    @Test
    void findHolidayDatesBetweenReturnsEmptySetWhenNoHolidaysInRange() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 12, 31);
        when(holidayRepository.findByDateBetweenOrderByDateAsc(start, end)).thenReturn(List.of());

        Set<LocalDate> holidayDates = service().findHolidayDatesBetween(start, end);

        assertTrue(holidayDates.isEmpty());
        verify(holidayRepository).findByDateBetweenOrderByDateAsc(start, end);
    }

    private static DataIntegrityViolationException constraintViolation(
            String constraintName, String message, String sqlState) {
        return new DataIntegrityViolationException(
                "could not execute statement [" + message + "]",
                new ConstraintViolationException(
                        "could not execute statement", new SQLException(message, sqlState), constraintName));
    }
}
