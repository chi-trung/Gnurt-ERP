package com.gnurt.erp.modules.hrm.application;

import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.AttendanceResponse;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.SaveAttendanceRequest;
import com.gnurt.erp.modules.hrm.domain.AttendanceRecord;
import com.gnurt.erp.modules.hrm.domain.Employee;
import com.gnurt.erp.modules.hrm.domain.LeaveStatus;
import com.gnurt.erp.modules.hrm.infrastructure.AttendanceRecordRepository;
import com.gnurt.erp.modules.hrm.infrastructure.EmployeeRepository;
import com.gnurt.erp.modules.hrm.infrastructure.LeaveRequestRepository;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Daily attendance recording with leave-conflict validation (issue #15 acceptance criteria).
 */
@Service
public class AttendanceService {

    private final AttendanceRecordRepository attendanceRepository;
    private final EmployeeRepository employeeRepository;
    private final LeaveRequestRepository leaveRequestRepository;

    public AttendanceService(AttendanceRecordRepository attendanceRepository,
                             EmployeeRepository employeeRepository,
                             LeaveRequestRepository leaveRequestRepository) {
        this.attendanceRepository = attendanceRepository;
        this.employeeRepository = employeeRepository;
        this.leaveRequestRepository = leaveRequestRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AttendanceResponse> list(UUID employeeId, LocalDate fromDate, LocalDate toDate,
                                                 Pageable pageable) {
        Specification<AttendanceRecord> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (employeeId != null) {
                predicates.add(cb.equal(root.get("employeeId"), employeeId));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("workDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("workDate"), toDate));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<AttendanceRecord> page = attendanceRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    /**
     * Records (or updates) the attendance of one employee for one work date. Logging a
     * conflicting attendance on a date covered by an APPROVED leave request is rejected.
     */
    @Transactional
    public AttendanceResponse record(SaveAttendanceRequest request) {
        Employee employee = employeeRepository.findById(request.employeeId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Employee not found: " + request.employeeId()));

        boolean approvedLeave = !leaveRequestRepository
                .findByEmployeeIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                        employee.getId(), LeaveStatus.APPROVED, request.workDate(), request.workDate())
                .isEmpty();
        if (approvedLeave) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "An approved leave request already covers " + request.workDate()
                            + " for employee " + employee.getEmployeeCode(),
                    List.of(new AppException.FieldIssue("workDate",
                            "Date is covered by an approved leave request")));
        }

        AttendanceRecord record = attendanceRepository
                .findByEmployeeIdAndWorkDate(employee.getId(), request.workDate())
                .orElseGet(() -> new AttendanceRecord(employee.getId(), request.workDate(), request.status()));
        record.record(request.status(), request.checkIn(), request.checkOut(), request.notes());
        AttendanceRecord saved = attendanceRepository.saveAndFlush(record);
        return new AttendanceResponse(saved.getId(), saved.getEmployeeId(), employee.getEmployeeCode(),
                employee.getFullName(), saved.getWorkDate(), saved.getCheckIn(), saved.getCheckOut(),
                saved.getStatus().name(), saved.getNotes());
    }

    private AttendanceResponse toResponse(AttendanceRecord record) {
        Employee employee = employeeRepository.findById(record.getEmployeeId()).orElse(null);
        return new AttendanceResponse(record.getId(), record.getEmployeeId(),
                employee != null ? employee.getEmployeeCode() : null,
                employee != null ? employee.getFullName() : null,
                record.getWorkDate(), record.getCheckIn(), record.getCheckOut(),
                record.getStatus().name(), record.getNotes());
    }
}
