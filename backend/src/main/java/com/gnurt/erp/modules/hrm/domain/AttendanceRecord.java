package com.gnurt.erp.modules.hrm.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Daily attendance record — one row per employee per work date.
 */
@Entity
@Table(name = "attendance_records")
public class AttendanceRecord extends AuditableEntity {

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(name = "check_in")
    private Instant checkIn;

    @Column(name = "check_out")
    private Instant checkOut;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private AttendanceStatus status;

    @Column(name = "notes")
    private String notes;

    protected AttendanceRecord() {
        // JPA
    }

    public AttendanceRecord(UUID employeeId, LocalDate workDate, AttendanceStatus status) {
        this.employeeId = employeeId;
        this.workDate = workDate;
        this.status = status;
    }

    public UUID getEmployeeId() {
        return employeeId;
    }

    public LocalDate getWorkDate() {
        return workDate;
    }

    public Instant getCheckIn() {
        return checkIn;
    }

    public Instant getCheckOut() {
        return checkOut;
    }

    public AttendanceStatus getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }

    public void record(AttendanceStatus status, Instant checkIn, Instant checkOut, String notes) {
        if (status != null) {
            this.status = status;
        }
        if (checkIn != null) {
            this.checkIn = checkIn;
        }
        if (checkOut != null) {
            this.checkOut = checkOut;
        }
        if (notes != null) {
            this.notes = notes;
        }
    }
}
