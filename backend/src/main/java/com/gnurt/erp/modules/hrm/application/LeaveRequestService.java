package com.gnurt.erp.modules.hrm.application;

import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.LeaveRequestResponse;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.SaveLeaveRequest;
import com.gnurt.erp.modules.hrm.domain.Employee;
import com.gnurt.erp.modules.hrm.domain.LeaveRequest;
import com.gnurt.erp.modules.hrm.domain.LeaveStatus;
import com.gnurt.erp.modules.hrm.infrastructure.EmployeeRepository;
import com.gnurt.erp.modules.hrm.infrastructure.LeaveRequestRepository;
import com.gnurt.erp.modules.approvals.api.ApprovalEngineFacade;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Leave request workflow: PENDING → APPROVED | REJECTED | CANCELLED (issue #15).
 */
@Service
public class LeaveRequestService {

    private final LeaveRequestRepository leaveRequestRepository;
    private final EmployeeRepository employeeRepository;
    private final ApplicationEventPublisher events;

    private final ApprovalEngineFacade approvalEngineFacade;

    public LeaveRequestService(LeaveRequestRepository leaveRequestRepository,
                               EmployeeRepository employeeRepository,
                               ApplicationEventPublisher events,
                               ApprovalEngineFacade approvalEngineFacade) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.employeeRepository = employeeRepository;
        this.events = events;
        this.approvalEngineFacade = approvalEngineFacade;
    }

    @Transactional(readOnly = true)
    public PageResponse<LeaveRequestResponse> list(LeaveStatus status, UUID employeeId, Pageable pageable) {
        Specification<LeaveRequest> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (employeeId != null) {
                predicates.add(cb.equal(root.get("employeeId"), employeeId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<LeaveRequest> page = leaveRequestRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional
    public LeaveRequestResponse create(SaveLeaveRequest request) {
        Employee employee = employeeRepository.findById(request.employeeId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Employee not found: " + request.employeeId()));
        LeaveRequest leaveRequest = new LeaveRequest(employee.getId(), request.leaveType(),
                request.startDate(), request.endDate(), request.reason());
        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        approvalEngineFacade.initiate("LEAVE_REQUEST", saved.getId(),
                "LR-" + saved.getId().toString().substring(0, 8).toUpperCase(),
                java.math.BigDecimal.ZERO);
        events.publishEvent(AuditLogEvent.of("LEAVE_REQUEST_CREATE", "LEAVE_REQUEST", saved.getId(),
                employee.getEmployeeCode(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public LeaveRequestResponse approve(UUID id, UUID actorId) {
        LeaveRequest leaveRequest = findLeaveRequest(id);
        leaveRequest.approve(actorId);
        leaveRequestRepository.saveAndFlush(leaveRequest);
        events.publishEvent(AuditLogEvent.of("LEAVE_REQUEST_APPROVE", "LEAVE_REQUEST", leaveRequest.getId(),
                leaveRequest.getId().toString(), null, snapshot(leaveRequest)));
        return toResponse(leaveRequest);
    }

    @Transactional
    public LeaveRequestResponse reject(UUID id, UUID actorId, String reason) {
        LeaveRequest leaveRequest = findLeaveRequest(id);
        leaveRequest.reject(actorId, reason);
        leaveRequestRepository.saveAndFlush(leaveRequest);
        events.publishEvent(AuditLogEvent.of("LEAVE_REQUEST_REJECT", "LEAVE_REQUEST", leaveRequest.getId(),
                leaveRequest.getId().toString(), null, snapshot(leaveRequest)));
        return toResponse(leaveRequest);
    }

    @Transactional
    public LeaveRequestResponse cancel(UUID id) {
        LeaveRequest leaveRequest = findLeaveRequest(id);
        leaveRequest.cancel();
        leaveRequestRepository.saveAndFlush(leaveRequest);
        return toResponse(leaveRequest);
    }

    private LeaveRequest findLeaveRequest(UUID id) {
        return leaveRequestRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Leave request not found: " + id));
    }

    private LeaveRequestResponse toResponse(LeaveRequest leaveRequest) {
        Employee employee = employeeRepository.findById(leaveRequest.getEmployeeId()).orElse(null);
        return new LeaveRequestResponse(leaveRequest.getId(), leaveRequest.getEmployeeId(),
                employee != null ? employee.getEmployeeCode() : null,
                employee != null ? employee.getFullName() : null,
                leaveRequest.getLeaveType().name(), leaveRequest.getStartDate(), leaveRequest.getEndDate(),
                leaveRequest.getTotalDays(), leaveRequest.getReason(), leaveRequest.getStatus().name(),
                leaveRequest.getApprovedBy(), leaveRequest.getApprovedAt());
    }

    private java.util.Map<String, Object> snapshot(LeaveRequest leaveRequest) {
        java.util.Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("employeeId", leaveRequest.getEmployeeId());
        snapshot.put("leaveType", leaveRequest.getLeaveType().name());
        snapshot.put("startDate", leaveRequest.getStartDate().toString());
        snapshot.put("endDate", leaveRequest.getEndDate().toString());
        snapshot.put("status", leaveRequest.getStatus().name());
        return snapshot;
    }
}
