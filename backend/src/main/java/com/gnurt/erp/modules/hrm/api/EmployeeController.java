package com.gnurt.erp.modules.hrm.api;

import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.EmployeeResponse;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.SaveEmployeeRequest;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.UpdateEmployeeRequest;
import com.gnurt.erp.modules.hrm.application.EmployeeService;
import com.gnurt.erp.modules.hrm.domain.EmploymentStatus;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/hrm/employees")
@Tag(name = "HRM - Employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('hrm:employee:read')")
    @Operation(summary = "Server-paginated employees with search and status filter")
    public ApiResponse<PageResponse<EmployeeResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) EmploymentStatus status,
            @PageableDefault(size = 20, sort = "employeeCode", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.ok(employeeService.list(search, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('hrm:employee:read')")
    @Operation(summary = "Get a single employee")
    public ApiResponse<EmployeeResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(employeeService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('hrm:employee:write')")
    @Operation(summary = "Create an employee (unique employee code and email)")
    public ResponseEntity<ApiResponse<EmployeeResponse>> create(@Valid @RequestBody SaveEmployeeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(employeeService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('hrm:employee:write')")
    @Operation(summary = "Update an employee (partial update)")
    public ApiResponse<EmployeeResponse> update(@PathVariable UUID id,
                                                @Valid @RequestBody UpdateEmployeeRequest request) {
        return ApiResponse.ok(employeeService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('hrm:employee:write')")
    @Operation(summary = "Change employment status")
    public ApiResponse<EmployeeResponse> changeStatus(@PathVariable UUID id,
                                                      @RequestParam EmploymentStatus status) {
        return ApiResponse.ok(employeeService.changeStatus(id, status));
    }
}
