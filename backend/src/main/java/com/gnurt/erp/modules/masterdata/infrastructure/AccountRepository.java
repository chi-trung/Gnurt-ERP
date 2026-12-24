package com.gnurt.erp.modules.masterdata.infrastructure;

import com.gnurt.erp.modules.masterdata.domain.Account;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Account> findByCode(String code);

    List<Account> findAllByOrderByCodeAsc();
}
