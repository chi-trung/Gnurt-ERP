package com.gnurt.erp.modules.accounting.infrastructure;

import com.gnurt.erp.modules.accounting.domain.FiscalPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FiscalPeriodRepository extends JpaRepository<FiscalPeriod, UUID> {

    Optional<FiscalPeriod> findByCode(String code);

    boolean existsByCode(String code);

    List<FiscalPeriod> findAllByOrderByStartDateAsc();

    @Query("select p from FiscalPeriod p where :date between p.startDate and p.endDate")
    List<FiscalPeriod> findCovering(@Param("date") LocalDate date);
}
