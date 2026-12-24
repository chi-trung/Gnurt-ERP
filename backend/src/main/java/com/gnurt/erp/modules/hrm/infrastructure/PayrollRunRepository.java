package com.gnurt.erp.modules.hrm.infrastructure;

import com.gnurt.erp.modules.hrm.domain.PayrollRun;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PayrollRunRepository extends JpaRepository<PayrollRun, UUID> {

    boolean existsByPeriodMonth(String periodMonth);

    @EntityGraph(attributePaths = "lines")
    @Query("select r from PayrollRun r where r.id = :id")
    Optional<PayrollRun> findWithLinesById(@Param("id") UUID id);

    @EntityGraph(attributePaths = "lines")
    List<PayrollRun> findAllByOrderByPeriodMonthDesc();
}
