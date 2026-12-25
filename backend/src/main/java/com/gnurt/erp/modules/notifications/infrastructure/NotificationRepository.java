package com.gnurt.erp.modules.notifications.infrastructure;

import com.gnurt.erp.modules.notifications.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    List<Notification> findByRecipientUserIdOrderByCreatedAtDesc(UUID recipientUserId);

    List<Notification> findByRoleCodeInOrderByCreatedAtDesc(Collection<String> roleCodes);

    boolean existsByEntityTypeAndEntityIdAndSeverity(String entityType, UUID entityId, String severity);
}
