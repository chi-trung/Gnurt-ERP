package com.gnurt.erp.modules.hrm.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;

/**
 * HRM employee record (docs/03-database-erd.md V7 — employees).
 */
@Entity
@Table(name = "employees")
public class Employee extends AuditableEntity {

    @Column(name = "employee_code", nullable = false, unique = true, length = 32)
    private String employeeCode;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "full_name", nullable = false, length = 128)
    private String fullName;

    @Column(name = "email", nullable = false, unique = true)
    private String email;

    @Column(name = "phone", length = 32)
    private String phone;

    @Column(name = "department_id")
    private UUID departmentId;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "position_title", length = 128)
    private String positionTitle;

    @Column(name = "hire_date")
    private LocalDate hireDate;

    @Column(name = "base_salary", nullable = false, precision = 19, scale = 4)
    private BigDecimal baseSalary = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private EmploymentStatus status = EmploymentStatus.ACTIVE;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Employee() {
        // JPA
    }

    public Employee(String employeeCode, String fullName, String email) {
        this.employeeCode = employeeCode;
        this.fullName = fullName;
        this.email = email;
        this.status = EmploymentStatus.ACTIVE;
    }

    public String getEmployeeCode() {
        return employeeCode;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public UUID getDepartmentId() {
        return departmentId;
    }

    public UUID getBranchId() {
        return branchId;
    }

    public String getPositionTitle() {
        return positionTitle;
    }

    public LocalDate getHireDate() {
        return hireDate;
    }

    public BigDecimal getBaseSalary() {
        return baseSalary;
    }

    public EmploymentStatus getStatus() {
        return status;
    }

    public long getVersion() {
        return version;
    }

    public void update(String fullName, String email, String phone, UUID departmentId, UUID branchId,
                       String positionTitle, LocalDate hireDate, BigDecimal baseSalary,
                       EmploymentStatus status, UUID userId) {
        if (fullName != null) {
            this.fullName = fullName;
        }
        if (email != null) {
            this.email = email;
        }
        if (phone != null) {
            this.phone = phone;
        }
        if (departmentId != null) {
            this.departmentId = departmentId;
        }
        if (branchId != null) {
            this.branchId = branchId;
        }
        if (positionTitle != null) {
            this.positionTitle = positionTitle;
        }
        if (hireDate != null) {
            this.hireDate = hireDate;
        }
        if (baseSalary != null) {
            this.baseSalary = baseSalary.setScale(4, RoundingMode.HALF_UP);
        }
        if (status != null) {
            this.status = status;
        }
        if (userId != null) {
            this.userId = userId;
        }
    }

    public void changeStatus(EmploymentStatus newStatus) {
        if (newStatus == null) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Status is required");
        }
        this.status = newStatus;
    }
}
