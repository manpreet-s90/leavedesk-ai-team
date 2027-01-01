package com.leavedesk.leavetype.api;

import java.util.UUID;

public record LeaveTypeResponse(
        UUID id,
        String code,
        String name,
        boolean active) {
}
