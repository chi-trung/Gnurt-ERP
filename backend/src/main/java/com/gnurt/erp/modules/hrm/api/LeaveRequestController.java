package com.gnurt.erp.modules.hrm.api;

import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.LeaveRequestResponse;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.RejectLeaveRequest;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.SaveLeaveRequest;
import com.gnurt.erp.modules.hrm.application.LeaveRequestService;
import com.gnurt.erp.modules.hrm.domain.LeaveStatus;
import com.gnurt.erp.shared.web.ApiResponse;
import com.gnurt.erp.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/hrm/leave-requests")
@Tag(name = "HRM - Leave Requests")
public class LeaveRequestController {

    private final LeaveRequestService leaveRequestService;

    public LeaveRequestController(LeaveRequestService leaveRequestService) {
        this.leaveRequestService = leaveRequestService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('hrm:employee:read')")
    @Operation(summary = "Server-paginated leave requests")
    public ApiResponse<PageResponse<LeaveRequestResponse>> list(
            @RequestParam(required = false) LeaveStatus status,
            @RequestParam(required = false) UUID employeeId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(leaveRequestService.list(status, employeeId, pageable));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('hrm:employee:write')")
    @Operation(summary = "Create a PENDING leave request")
    public ResponseEntity<ApiResponse<LeaveRequestResponse>> create(@Valid @RequestBody SaveLeaveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(leaveRequestService.create(request), "Created"));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('hrm:leave:approve')")
    @Operation(summary = "Approve a pending leave request")
    public ApiResponse<LeaveRequestResponse> approve(@PathVariable UUID id, Authentication authentication) {
        return ApiResponse.ok(leaveRequestService.approve(id, actorId(authentication)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('hrm:leave:approve')")
    @Operation(summary = "Reject a pending leave request (reason required)")
    public ApiResponse<LeaveRequestResponse> reject(@PathVariable UUID id,
                                                    @Valid @RequestBody RejectLeaveRequest request,
                                                    Authentication authentication) {
        return ApiResponse.ok(leaveRequestService.reject(id, actorId(authentication), request.reason()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('hrm:employee:write')")
    @Operation(summary = "Cancel a PENDING leave request")
    public ApiResponse<LeaveRequestResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(leaveRequestService.cancel(id));
    }

    private UUID actorId(Authentication authentication) {
        return authentication == null ? null : UUID.fromString(authentication.getName());
    }
}
