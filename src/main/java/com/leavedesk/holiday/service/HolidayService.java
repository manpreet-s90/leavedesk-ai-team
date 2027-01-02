package com.leavedesk.holiday.service;

import com.leavedesk.holiday.api.HolidayCreateRequest;
import com.leavedesk.holiday.api.HolidayResponse;
import com.leavedesk.holiday.api.HolidayUpdateRequest;
import com.leavedesk.holiday.domain.DuplicateHolidayDateException;
import com.leavedesk.holiday.domain.Holiday;
import com.leavedesk.holiday.domain.HolidayNotFoundException;
import com.leavedesk.holiday.repository.HolidayRepository;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Maintains the single company-wide holiday calendar and exposes the holiday
 * lookup used by working-day calculation (SCRUM-6, SDD §3, §4, §5, §7).
 *
 * <p>AC 14 invariant: this service depends only on {@link HolidayRepository},
 * publishes no events, and has no dependency on any leave-request repository,
 * service, or entity — nothing in this class can read or rewrite leave-day data.
 */
@Service
public class HolidayService {

    private static final String DUPLICATE_DATE_CONSTRAINT = "holiday_date_unique";

    private final HolidayRepository holidayRepository;

    public HolidayService(HolidayRepository holidayRepository) {
        this.holidayRepository = holidayRepository;
    }

    @Transactional(readOnly = true)
    public List<HolidayResponse> list(Integer year) {
        List<Holiday> holidays = year == null
                ? holidayRepository.findAllByOrderByDateAsc()
                : holidayRepository.findByDateBetweenOrderByDateAsc(
                        LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
        return holidays.stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public HolidayResponse create(HolidayCreateRequest request) {
        if (holidayRepository.existsByDate(request.date())) {
            throw new DuplicateHolidayDateException(request.date());
        }

        Holiday holiday = new Holiday(request.date(), request.name());

        try {
            // Flush inside the service so a concurrent insert that wins the
            // unique constraint on date is translated here rather than
            // escaping as a raw constraint violation at commit.
            return toResponse(holidayRepository.saveAndFlush(holiday));
        } catch (DataIntegrityViolationException ex) {
            if (isDuplicateDateViolation(ex)) {
                throw new DuplicateHolidayDateException(request.date(), ex);
            }
            throw ex;
        }
    }

    @Transactional
    public HolidayResponse update(UUID holidayId, HolidayUpdateRequest request) {
        Holiday holiday = holidayRepository.findById(holidayId)
                .orElseThrow(() -> new HolidayNotFoundException(holidayId));

        if (!request.date().equals(holiday.getDate())
                && holidayRepository.existsByDateAndIdNot(request.date(), holidayId)) {
            throw new DuplicateHolidayDateException(request.date());
        }

        holiday.setDate(request.date());
        holiday.setName(request.name());

        try {
            // Flush inside the service so a concurrent move that wins the
            // unique constraint on date is translated here rather than
            // escaping as a raw constraint violation at commit.
            return toResponse(holidayRepository.saveAndFlush(holiday));
        } catch (DataIntegrityViolationException ex) {
            if (isDuplicateDateViolation(ex)) {
                throw new DuplicateHolidayDateException(request.date(), ex);
            }
            throw ex;
        }
    }

    @Transactional
    public void delete(UUID holidayId) {
        Holiday holiday = holidayRepository.findById(holidayId)
                .orElseThrow(() -> new HolidayNotFoundException(holidayId));
        holidayRepository.delete(holiday);
    }

    /**
     * Returns the configured holiday dates in the inclusive range
     * ({@code startInclusive <= date <= endInclusive}). The caller guarantees
     * {@code startInclusive <= endInclusive}; an unmatched range returns an
     * empty set. This is an in-process module interface for the future Leave
     * Request working-day calculator (design §7) — it applies no weekend logic
     * and performs no day counting.
     */
    @Transactional(readOnly = true)
    public Set<LocalDate> findHolidayDatesBetween(LocalDate startInclusive, LocalDate endInclusive) {
        return holidayRepository.findByDateBetweenOrderByDateAsc(startInclusive, endInclusive).stream()
                .map(Holiday::getDate)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private boolean isDuplicateDateViolation(DataIntegrityViolationException exception) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current instanceof org.hibernate.exception.ConstraintViolationException constraintViolation
                    && DUPLICATE_DATE_CONSTRAINT.equalsIgnoreCase(constraintViolation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    private HolidayResponse toResponse(Holiday holiday) {
        return new HolidayResponse(
                holiday.getId(),
                holiday.getDate(),
                holiday.getName());
    }
}
