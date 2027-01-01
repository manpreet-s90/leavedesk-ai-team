package com.leavedesk.leavetype.domain;

public class DuplicateLeaveTypeCodeException extends RuntimeException {

    public DuplicateLeaveTypeCodeException(String code) {
        super("Leave type code already exists: " + code);
    }

    public DuplicateLeaveTypeCodeException(String code, Throwable cause) {
        super("Leave type code already exists: " + code, cause);
    }
}
