package com.leavedesk.leavetype.api;

import com.leavedesk.leavetype.service.LeaveTypeService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LeaveTypeController {

    private final LeaveTypeService leaveTypeService;

    public LeaveTypeController(LeaveTypeService leaveTypeService) {
        this.leaveTypeService = leaveTypeService;
    }

    @GetMapping("/api/v1/leave-types")
    public ResponseEntity<List<LeaveTypeResponse>> list() {
        return ResponseEntity.ok(leaveTypeService.list());
    }

    @PostMapping("/api/v1/hr/leave-types")
    public ResponseEntity<LeaveTypeResponse> create(
            @Valid @RequestBody LeaveTypeCreateRequest request) {
        LeaveTypeResponse created = leaveTypeService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/leave-types/" + created.id()))
                .body(created);
    }

    @PutMapping("/api/v1/hr/leave-types/{leaveTypeId}")
    public ResponseEntity<LeaveTypeResponse> update(
            @PathVariable UUID leaveTypeId,
            @Valid @RequestBody LeaveTypeUpdateRequest request) {
        return ResponseEntity.ok(leaveTypeService.update(leaveTypeId, request));
    }
}
