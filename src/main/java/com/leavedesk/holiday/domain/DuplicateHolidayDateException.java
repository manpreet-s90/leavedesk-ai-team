package com.leavedesk.holiday.domain;

import java.time.LocalDate;

public class DuplicateHolidayDateException extends RuntimeException {

    public DuplicateHolidayDateException(LocalDate date) {
        super("Holiday date already exists: " + date);
    }

    public DuplicateHolidayDateException(LocalDate date, Throwable cause) {
        super("Holiday date already exists: " + date, cause);
    }
}
