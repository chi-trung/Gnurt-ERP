package com.gnurt.erp.modules.notifications.application;

import com.gnurt.erp.modules.notifications.api.dto.NotificationDtos.NotificationDto;
import com.gnurt.erp.modules.notifications.domain.Notification;
import com.gnurt.erp.modules.notifications.infrastructure.NotificationRepository;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Notification center & SLA reminder scanner (issue #109).
 */
@Service
public class NotificationService {

    private static final String SLA_SEVERITY = "WARNING";

    private final NotificationRepository repository;
    private final NotificationSseService sseService;
    private final JdbcTemplate jdbcTemplate;

    public NotificationService(NotificationRepository repository,
                               NotificationSseService sseService,
                               JdbcTemplate jdbcTemplate) {
        this.repository = repository;
        this.sseService = sseService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> listForCurrentUser(boolean unreadOnly, Authentication authentication) {
        UUID userId = userId(authentication);
        Set<String> roles = roleCodes(authentication);
        Map<UUID, Notification> byId = new LinkedHashMap<>();
        if (userId != null) {
            repository.findByRecipientUserIdOrderByCreatedAtDesc(userId)
                    .forEach(notification -> byId.put(notification.getId(), notification));
        }
        if (!roles.isEmpty()) {
            repository.findByRoleCodeInOrderByCreatedAtDesc(roles)
                    .forEach(notification -> byId.putIfAbsent(notification.getId(), notification));
        }
        return byId.values().stream()
                .filter(notification -> !unreadOnly || !notification.isRead())
                .sorted(Comparator.comparing(Notification::getCreatedAt).reversed())
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public NotificationDto markRead(UUID id) {
        Notification notification = repository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Notification not found: " + id));
        notification.markRead();
        repository.saveAndFlush(notification);
        return toDto(notification);
    }

    @Transactional
    public int markAllRead(Authentication authentication) {
        int updated = 0;
        for (NotificationDto dto : listForCurrentUser(true, authentication)) {
            Notification notification = repository.findById(dto.id()).orElse(null);
            if (notification != null && !notification.isRead()) {
                notification.markRead();
                repository.save(notification);
                updated++;
            }
        }
        repository.flush();
        return updated;
    }

    /**
     * Persists a notification and pushes it through the SSE registry. Runs in its own
     * transaction so it can be invoked from an AFTER_COMMIT audit listener.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public NotificationDto publish(UUID recipientUserId, String roleCode, String severity, String title,
                                   String body, String entityType, UUID entityId) {
        Notification notification = new Notification(recipientUserId, roleCode, severity, title, body,
                entityType, entityId);
        Notification saved = repository.saveAndFlush(notification);
        sseService.push(saved);
        return toDto(saved);
    }

    /**
     * Detects documents pending approval for more than 24 hours and creates WARNING notifications
     * idempotently (one per document entity).
     */
    @Transactional
    public int scanSla() {
        int created = 0;
        created += scanTable("purchase_requisitions", "pr_no", "status = 'PENDING_APPROVAL'",
                "PR", "PURCHASING", "purchase requisition");
        created += scanTable("purchase_orders", "po_no", "status = 'PENDING_APPROVAL'",
                "PO", "DIRECTOR", "purchase order");
        created += scanTable("sales_orders", "so_no", "status = 'PENDING_APPROVAL'",
                "SO", "DIRECTOR", "sales order");
        created += scanTable("stock_adjustments", "adjustment_no", "status = 'PENDING_APPROVAL'",
                "STOCK_ADJUSTMENT", "DIRECTOR", "stock adjustment");
        created += scanTable("leave_requests", null, "status = 'PENDING'",
                "LEAVE_REQUEST", "HR", "leave request");
        return created;
    }

    private int scanTable(String table, String docNoColumn, String condition, String entityType,
                          String roleCode, String label) {
        String select = "select id, " + (docNoColumn == null ? "id::text" : docNoColumn + " as doc_no")
                + " from " + table
                + " where " + condition
                + " and updated_at < now() - interval '24 hours'";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(select);
        int created = 0;
        for (Map<String, Object> row : rows) {
            UUID entityId = (UUID) row.get("id");
            if (repository.existsByEntityTypeAndEntityIdAndSeverity(entityType, entityId, SLA_SEVERITY)) {
                continue;
            }
            String docNo = row.get("doc_no") == null ? entityId.toString() : row.get("doc_no").toString();
            publish(null, roleCode, SLA_SEVERITY,
                    "SLA breach: " + label + " " + docNo + " is pending over 24h",
                    "The " + label + " " + docNo + " has been waiting for approval for more than 24 hours.",
                    entityType, entityId);
            created++;
        }
        return created;
    }

    // ---------------------------------------------------------------- helpers

    private UUID userId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private Set<String> roleCodes(Authentication authentication) {
        if (authentication == null) {
            return Set.of();
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority != null && authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .collect(Collectors.toSet());
    }

    private NotificationDto toDto(Notification notification) {
        return new NotificationDto(notification.getId(), notification.getSeverity(), notification.getTitle(),
                notification.getBody(), notification.getEntityType(), notification.getEntityId(),
                notification.isRead(), notification.getReadAt(), notification.getCreatedAt());
    }
}
