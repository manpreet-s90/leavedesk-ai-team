package com.leavedesk.leavetype.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record LeaveTypeUpdateRequest(
        String code,
        @NotBlank
        String name,
        @NotNull
        Boolean active) {
}
