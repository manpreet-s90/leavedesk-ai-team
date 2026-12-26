package com.leavedesk.leavetype.domain;

import java.util.UUID;

public class LeaveTypeNotFoundException extends RuntimeException {

    public LeaveTypeNotFoundException(UUID id) {
        super("Leave type not found: " + id);
    }
}
