package com.gnurt.erp.modules.files.infrastructure;

import com.gnurt.erp.modules.files.domain.DocumentAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DocumentAttachmentRepository extends JpaRepository<DocumentAttachment, UUID> {

    List<DocumentAttachment> findByEntityTypeAndEntityIdOrderByCreatedAtDesc(String entityType, UUID entityId);

    List<DocumentAttachment> findAllByOrderByCreatedAtDesc();
}
