package com.gnurt.erp.modules.masterdata.infrastructure;

import com.gnurt.erp.modules.masterdata.domain.Tax;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaxRepository extends JpaRepository<Tax, UUID> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Tax> findByCodeIgnoreCase(String code);

    Optional<Tax> findFirstByDefaultTaxTrue();

    List<Tax> findAllByOrderByCodeAsc();
}
