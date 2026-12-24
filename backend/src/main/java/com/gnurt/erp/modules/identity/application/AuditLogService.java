package com.gnurt.erp.modules.identity.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.identity.api.dto.AuditLogDtos.AuditLogResponse;
import com.gnurt.erp.modules.identity.application.mapper.AuditLogMapper;
import com.gnurt.erp.modules.identity.domain.AuditLog;
import com.gnurt.erp.modules.identity.infrastructure.AuditLogRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Append-only audit trail (docs/design/issue-21-audit-log-api.md).
 * Rows are written once and only queried afterwards — there is no update or delete path.
 */
@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);
    private static final Pattern SENSITIVE_KEY =
            Pattern.compile("(?i)(password|token|secret|authorization|credential)");
    private static final String REDACTED = "[REDACTED]";

    private final AuditLogRepository repository;
    private final AuditLogMapper mapper;
    private final ObjectMapper objectMapper;

    public AuditLogService(AuditLogRepository repository, AuditLogMapper mapper, ObjectMapper objectMapper) {
        this.repository = repository;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    /**
     * Appends one immutable audit row. Runs in its own transaction so an audit row is
     * durable even when the publisher's transaction is already committed (AFTER_COMMIT).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditLogEvent event) {
        AuditLog entry = new AuditLog(event.action(), event.entityType(), event.entityId(), event.entityNo());
        entry.assignActor(resolveActorId(event), resolveActorEmail(event));
        entry.assignSnapshots(sanitize(event.before()), sanitize(event.after()));
        entry.assignIpAddress(resolveIp(event));
        repository.save(entry);
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> search(String entityType, UUID entityId, UUID actorId, String action,
                                                  LocalDate fromDate, LocalDate toDate, Pageable pageable) {
        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (entityType != null && !entityType.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("entityType")), entityType.toLowerCase(Locale.ROOT)));
            }
            if (entityId != null) {
                predicates.add(cb.equal(root.get("entityId"), entityId));
            }
            if (actorId != null) {
                predicates.add(cb.equal(root.get("actorId"), actorId));
            }
            if (action != null && !action.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("action")), action.toLowerCase(Locale.ROOT)));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), startOfDayUtc(fromDate)));
            }
            if (toDate != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), startOfDayUtc(toDate.plusDays(1))));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<AuditLog> page = repository.findAll(spec, pageable);
        return PageResponse.of(page, mapper::toResponse);
    }

    private Instant startOfDayUtc(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> sanitize(Object value) {
        if (value == null) {
            return null;
        }
        Map<String, Object> raw = objectMapper.convertValue(value, new TypeReference<Map<String, Object>>() {
        });
        return (Map<String, Object>) redact(raw);
    }

    private Object redact(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> clean = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                String name = String.valueOf(key);
                if (SENSITIVE_KEY.matcher(name).find()) {
                    clean.put(name, REDACTED);
                } else {
                    clean.put(name, redact(item));
                }
            });
            return clean;
        }
        if (value instanceof List<?> list) {
            List<Object> clean = new ArrayList<>(list.size());
            list.forEach(item -> clean.add(redact(item)));
            return clean;
        }
        return value;
    }

    private UUID resolveActorId(AuditLogEvent event) {
        if (event.actorId() != null) {
            return event.actorId();
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt) {
            return parseUuid(jwt.getToken().getSubject());
        }
        if (authentication != null && authentication.isAuthenticated()) {
            return parseUuid(authentication.getName());
        }
        return null;
    }

    private String resolveActorEmail(AuditLogEvent event) {
        if (event.actorEmail() != null) {
            return event.actorEmail();
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getClaimAsString("email");
        }
        return null;
    }

    private String resolveIp(AuditLogEvent event) {
        if (event.ipAddress() != null) {
            return event.ipAddress();
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            var request = attributes.getRequest();
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
            return request.getRemoteAddr();
        }
        return null;
    }

    private UUID parseUuid(String value) {
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            log.debug("Audit actor is not a UUID: {}", value);
            return null;
        }
    }
}
