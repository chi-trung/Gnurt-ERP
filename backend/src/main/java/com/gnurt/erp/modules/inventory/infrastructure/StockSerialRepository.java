package com.gnurt.erp.modules.inventory.infrastructure;

import com.gnurt.erp.modules.inventory.domain.StockSerial;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockSerialRepository extends JpaRepository<StockSerial, UUID>,
        JpaSpecificationExecutor<StockSerial> {

    Optional<StockSerial> findBySerialNoIgnoreCase(String serialNo);

    List<StockSerial> findBySerialNoIn(List<String> serialNos);
}
