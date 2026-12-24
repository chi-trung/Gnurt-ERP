package com.gnurt.erp.modules.hrm.infrastructure;

import com.gnurt.erp.modules.hrm.domain.LeaveRequest;
import com.gnurt.erp.modules.hrm.domain.LeaveStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, UUID>,
        JpaSpecificationExecutor<LeaveRequest> {

    List<LeaveRequest> findByEmployeeIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            UUID employeeId, LeaveStatus status, LocalDate firstDay, LocalDate lastDay);

    List<LeaveRequest> findByStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            LeaveStatus status, LocalDate firstDay, LocalDate lastDay);
}
