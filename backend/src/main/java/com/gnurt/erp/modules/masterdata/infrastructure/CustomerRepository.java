package com.gnurt.erp.modules.masterdata.infrastructure;

import com.gnurt.erp.modules.masterdata.domain.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID>, JpaSpecificationExecutor<Customer> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Customer> findByCodeIgnoreCase(String code);

    List<Customer> findAllByOrderByCodeAsc();
}
