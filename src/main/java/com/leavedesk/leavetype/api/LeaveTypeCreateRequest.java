package com.leavedesk.leavetype.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LeaveTypeCreateRequest(
        @NotBlank
        @Pattern(regexp = "^[A-Z_]+$")
        String code,
        @NotBlank
        String name,
        Boolean active) {

    public LeaveTypeCreateRequest {
        if (active == null) {
            active = Boolean.TRUE;
        }
    }
}
