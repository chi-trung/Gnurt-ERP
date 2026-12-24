package com.gnurt.erp.modules.hrm.api.dto;

import com.gnurt.erp.modules.hrm.domain.AttendanceStatus;
import com.gnurt.erp.modules.hrm.domain.EmploymentStatus;
import com.gnurt.erp.modules.hrm.domain.LeaveType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * REST payloads for /api/v1/hrm (matches frontend/src/api/hrmApi.ts).
 */
public final class HrmDtos {

    private HrmDtos() {
    }

    // ---------------------------------------------------------------- employees

    public record EmployeeResponse(
            UUID id,
            String employeeCode,
            UUID userId,
            String fullName,
            String email,
            String phone,
            UUID departmentId,
            String departmentName,
            UUID branchId,
            String branchCode,
            String positionTitle,
            LocalDate hireDate,
            BigDecimal baseSalary,
            String status,
            long version) {
    }

    public record SaveEmployeeRequest(
            @NotBlank(message = "Employee code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Employee code must be uppercase letters, digits, dash or underscore")
            @Size(max = 32) String employeeCode,
            UUID userId,
            @NotBlank(message = "Full name is required") @Size(max = 128) String fullName,
            @NotBlank(message = "Email is required") @Email(message = "Email must be a valid address") String email,
            @Size(max = 32) String phone,
            UUID departmentId,
            UUID branchId,
            @Size(max = 128) String positionTitle,
            LocalDate hireDate,
            @NotNull(message = "Base salary is required")
            @DecimalMin(value = "0", message = "Base salary must be >= 0") BigDecimal baseSalary,
            EmploymentStatus status) {
    }

    public record UpdateEmployeeRequest(
            @Size(max = 128) String fullName,
            @Email(message = "Email must be a valid address") String email,
            @Size(max = 32) String phone,
            UUID departmentId,
            UUID branchId,
            @Size(max = 128) String positionTitle,
            LocalDate hireDate,
            @DecimalMin(value = "0", message = "Base salary must be >= 0") BigDecimal baseSalary,
            EmploymentStatus status,
            UUID userId) {
    }

    // ---------------------------------------------------------------- attendance

    public record SaveAttendanceRequest(
            @NotNull(message = "Employee is required") UUID employeeId,
            @NotNull(message = "Work date is required") LocalDate workDate,
            @NotNull(message = "Status is required") AttendanceStatus status,
            Instant checkIn,
            Instant checkOut,
            @Size(max = 255) String notes) {
    }

    public record AttendanceResponse(
            UUID id,
            UUID employeeId,
            String employeeCode,
            String employeeName,
            LocalDate workDate,
            Instant checkIn,
            Instant checkOut,
            String status,
            String notes) {
    }

    // ---------------------------------------------------------------- leave requests

    public record SaveLeaveRequest(
            @NotNull(message = "Employee is required") UUID employeeId,
            @NotNull(message = "Leave type is required") LeaveType leaveType,
            @NotNull(message = "Start date is required") LocalDate startDate,
            @NotNull(message = "End date is required") LocalDate endDate,
            @Size(max = 255) String reason) {
    }

    public record RejectLeaveRequest(
            @NotBlank(message = "A rejection reason is required") @Size(max = 255) String reason) {
    }

    public record LeaveRequestResponse(
            UUID id,
            UUID employeeId,
            String employeeCode,
            String employeeName,
            String leaveType,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal totalDays,
            String reason,
            String status,
            UUID approvedBy,
            Instant approvedAt) {
    }
}
