package com.leavedesk.holiday.api;

import java.time.LocalDate;
import java.util.UUID;

public record HolidayResponse(
        UUID id,
        LocalDate date,
        String name) {
}
