package com.gnurt.erp.modules.hrm.api;

import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.AttendanceResponse;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.SaveAttendanceRequest;
import com.gnurt.erp.modules.hrm.application.AttendanceService;
import com.gnurt.erp.shared.web.ApiResponse;
import com.gnurt.erp.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/hrm/attendance")
@Tag(name = "HRM - Attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('hrm:employee:read')")
    @Operation(summary = "List attendance records with employee and date filters")
    public ApiResponse<PageResponse<AttendanceResponse>> list(
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @PageableDefault(size = 20, sort = "workDate", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(attendanceService.list(employeeId, fromDate, toDate, pageable));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('hrm:employee:write')")
    @Operation(summary = "Record attendance for an employee (rejects dates covered by approved leave)")
    public ResponseEntity<ApiResponse<AttendanceResponse>> record(@Valid @RequestBody SaveAttendanceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(attendanceService.record(request), "Recorded"));
    }
}
