package com.gnurt.erp.modules.masterdata.infrastructure;

import com.gnurt.erp.modules.masterdata.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Category> findByCodeIgnoreCase(String code);

    List<Category> findAllByOrderByCodeAsc();
}
