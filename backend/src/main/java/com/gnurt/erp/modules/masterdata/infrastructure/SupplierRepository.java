package com.gnurt.erp.modules.masterdata.infrastructure;

import com.gnurt.erp.modules.masterdata.domain.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupplierRepository extends JpaRepository<Supplier, UUID>, JpaSpecificationExecutor<Supplier> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Supplier> findByCodeIgnoreCase(String code);

    List<Supplier> findAllByOrderByCodeAsc();
}
