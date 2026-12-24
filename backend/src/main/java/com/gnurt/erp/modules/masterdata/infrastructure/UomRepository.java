package com.gnurt.erp.modules.masterdata.infrastructure;

import com.gnurt.erp.modules.masterdata.domain.Uom;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UomRepository extends JpaRepository<Uom, UUID> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Uom> findByCodeIgnoreCase(String code);

    List<Uom> findAllByOrderByCodeAsc();
}
