package com.leavedesk.leavetype.service;

import com.leavedesk.leavetype.api.LeaveTypeCreateRequest;
import com.leavedesk.leavetype.api.LeaveTypeResponse;
import com.leavedesk.leavetype.api.LeaveTypeUpdateRequest;
import com.leavedesk.leavetype.domain.DuplicateLeaveTypeCodeException;
import com.leavedesk.leavetype.domain.LeaveType;
import com.leavedesk.leavetype.domain.LeaveTypeCodeImmutableException;
import com.leavedesk.leavetype.domain.LeaveTypeNotFoundException;
import com.leavedesk.leavetype.repository.LeaveTypeRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeaveTypeService {

    private static final String DUPLICATE_CODE_CONSTRAINT = "leave_type_code_upper_idx";

    private final LeaveTypeRepository leaveTypeRepository;

    public LeaveTypeService(LeaveTypeRepository leaveTypeRepository) {
        this.leaveTypeRepository = leaveTypeRepository;
    }

    @Transactional(readOnly = true)
    public List<LeaveTypeResponse> list() {
        return leaveTypeRepository.findAllByOrderByCodeAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public LeaveTypeResponse create(LeaveTypeCreateRequest request) {
        if (leaveTypeRepository.existsByCodeIgnoreCase(request.code())) {
            throw new DuplicateLeaveTypeCodeException(request.code());
        }

        LeaveType leaveType = new LeaveType(
                request.code(),
                request.name(),
                Boolean.TRUE.equals(request.active()));

        try {
            // Flush inside the service so a concurrent insert that wins the
            // case-insensitive unique index on UPPER(code) is translated here
            // rather than escaping as a raw constraint violation at commit.
            return toResponse(leaveTypeRepository.saveAndFlush(leaveType));
        } catch (DataIntegrityViolationException ex) {
            if (isDuplicateCodeViolation(ex)) {
                throw new DuplicateLeaveTypeCodeException(request.code(), ex);
            }
            throw ex;
        }
    }

    private boolean isDuplicateCodeViolation(DataIntegrityViolationException exception) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current instanceof org.hibernate.exception.ConstraintViolationException constraintViolation
                    && DUPLICATE_CODE_CONSTRAINT.equalsIgnoreCase(constraintViolation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    @Transactional
    public LeaveTypeResponse update(UUID leaveTypeId, LeaveTypeUpdateRequest request) {
        LeaveType leaveType = leaveTypeRepository.findById(leaveTypeId)
                .orElseThrow(() -> new LeaveTypeNotFoundException(leaveTypeId));

        if (request.code() != null && !request.code().equalsIgnoreCase(leaveType.getCode())) {
            throw new LeaveTypeCodeImmutableException(request.code());
        }

        leaveType.setName(request.name());
        leaveType.setActive(Boolean.TRUE.equals(request.active()));
        return toResponse(leaveTypeRepository.save(leaveType));
    }

    private LeaveTypeResponse toResponse(LeaveType leaveType) {
        return new LeaveTypeResponse(
                leaveType.getId(),
                leaveType.getCode(),
                leaveType.getName(),
                leaveType.isActive());
    }
}
