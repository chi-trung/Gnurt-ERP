package com.gnurt.erp.modules.notifications.api;

import com.gnurt.erp.modules.notifications.api.dto.NotificationDtos.NotificationDto;
import com.gnurt.erp.modules.notifications.api.dto.NotificationDtos.SlaScanResponse;
import com.gnurt.erp.modules.notifications.application.NotificationService;
import com.gnurt.erp.modules.notifications.application.NotificationSseService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Real-time notification center & SSE stream endpoints (issue #109,
 * docs/04-api-conventions.md).
 */
@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications - Real-time Center")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationSseService sseService;

    public NotificationController(NotificationService notificationService,
                                  NotificationSseService sseService) {
        this.notificationService = notificationService;
        this.sseService = sseService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List notifications addressed to the current user or any of their roles")
    public ApiResponse<List<NotificationDto>> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            Authentication authentication) {
        return ApiResponse.ok(notificationService.listForCurrentUser(unreadOnly, authentication));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Server-Sent Events stream pushing new notifications in real time (30s heartbeat)")
    public SseEmitter stream(Authentication authentication) {
        UUID userId = null;
        if (authentication != null && authentication.getName() != null) {
            try {
                userId = UUID.fromString(authentication.getName());
            } catch (IllegalArgumentException ignored) {
                userId = null;
            }
        }
        Set<String> roles = authentication == null ? Set.of()
                : authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority != null && authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .collect(Collectors.toSet());
        return sseService.subscribe(userId == null ? new UUID(0L, 0L) : userId, roles);
    }

    @PostMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mark a notification as read")
    public ApiResponse<NotificationDto> markRead(@PathVariable UUID id) {
        return ApiResponse.ok(notificationService.markRead(id));
    }

    @PostMapping("/read-all")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mark every notification addressed to the current user as read")
    public ApiResponse<SlaScanResponse> markAllRead(Authentication authentication) {
        return ApiResponse.ok(new SlaScanResponse(notificationService.markAllRead(authentication)));
    }

    @PostMapping("/scan-sla")
    @PreAuthorize("hasAuthority('reporting:dashboard:read')")
    @Operation(summary = "Detect documents pending approval for more than 24h and raise SLA WARNING notifications")
    public ApiResponse<SlaScanResponse> scanSla() {
        return ApiResponse.ok(new SlaScanResponse(notificationService.scanSla()));
    }
}
