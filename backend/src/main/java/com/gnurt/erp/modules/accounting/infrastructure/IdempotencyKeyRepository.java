package com.gnurt.erp.modules.accounting.infrastructure;

import com.gnurt.erp.modules.accounting.domain.IdempotencyKey;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, String> {
}
