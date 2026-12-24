package com.gnurt.erp.modules.masterdata.infrastructure;

import com.gnurt.erp.modules.masterdata.domain.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product> {

    boolean existsBySkuIgnoreCase(String sku);

    Optional<Product> findBySkuIgnoreCase(String sku);

    List<Product> findAllByOrderBySkuAsc();

    List<Product> findBySkuContainingIgnoreCaseOrNameContainingIgnoreCase(String sku, String name);
}
