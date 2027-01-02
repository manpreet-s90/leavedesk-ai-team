package com.leavedesk.holiday.api;

import com.leavedesk.holiday.service.HolidayService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HolidayController {

    private final HolidayService holidayService;

    public HolidayController(HolidayService holidayService) {
        this.holidayService = holidayService;
    }

    @GetMapping("/api/v1/holidays")
    public ResponseEntity<List<HolidayResponse>> list(
            @RequestParam(required = false) @Pattern(regexp = "\\d{4}") String year) {
        Integer yearValue = year == null ? null : Integer.valueOf(year);
        return ResponseEntity.ok(holidayService.list(yearValue));
    }

    @PostMapping("/api/v1/hr/holidays")
    public ResponseEntity<HolidayResponse> create(
            @Valid @RequestBody HolidayCreateRequest request) {
        HolidayResponse created = holidayService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/api/v1/hr/holidays/{holidayId}")
    public ResponseEntity<HolidayResponse> update(
            @PathVariable UUID holidayId,
            @Valid @RequestBody HolidayUpdateRequest request) {
        return ResponseEntity.ok(holidayService.update(holidayId, request));
    }

    @DeleteMapping("/api/v1/hr/holidays/{holidayId}")
    public ResponseEntity<Void> delete(@PathVariable UUID holidayId) {
        holidayService.delete(holidayId);
        return ResponseEntity.noContent().build();
    }
}
