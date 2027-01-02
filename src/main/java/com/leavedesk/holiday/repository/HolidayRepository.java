package com.leavedesk.holiday.repository;

import com.leavedesk.holiday.domain.Holiday;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HolidayRepository extends JpaRepository<Holiday, UUID> {

    List<Holiday> findAllByOrderByDateAsc();

    List<Holiday> findByDateBetweenOrderByDateAsc(LocalDate startInclusive, LocalDate endInclusive);

    boolean existsByDate(LocalDate date);

    boolean existsByDateAndIdNot(LocalDate date, UUID id);
}
