package com.leavedesk.holiday.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record HolidayUpdateRequest(
        @NotNull
        LocalDate date,
        @NotBlank
        String name) {
}
