package com.leavedesk.leavetype.domain;

public class LeaveTypeCodeImmutableException extends RuntimeException {

    public LeaveTypeCodeImmutableException(String code) {
        super("Leave type code is immutable: " + code);
    }
}
