package com.gnurt.erp.modules.purchasing.infrastructure;

import com.gnurt.erp.modules.purchasing.domain.Rfq;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface RfqRepository extends JpaRepository<Rfq, UUID>, JpaSpecificationExecutor<Rfq> {
}
