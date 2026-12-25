package com.gnurt.erp.modules.inventory.infrastructure;

import com.gnurt.erp.modules.inventory.domain.ReorderSuggestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.UUID;

public interface ReorderSuggestionRepository extends JpaRepository<ReorderSuggestion, UUID>,
        JpaSpecificationExecutor<ReorderSuggestion> {

    List<ReorderSuggestion> findByStatus(String status);

    long countByStatus(String status);
}
