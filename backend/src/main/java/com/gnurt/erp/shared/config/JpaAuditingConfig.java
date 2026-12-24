package com.gnurt.erp.shared.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

/**
 * Enables @CreatedDate / @LastModifiedDate / @CreatedBy / @LastModifiedBy on AuditableEntity.
 * When no authenticated principal is present (bootstrap/seeding) the audited user is left null.
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorAware")
public class JpaAuditingConfig {

    @Bean
    public AuditorAware<UUID> auditorAware() {
        return () -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !authentication.isAuthenticated()) {
                return Optional.empty();
            }
            try {
                return Optional.of(UUID.fromString(authentication.getName()));
            } catch (IllegalArgumentException ex) {
                return Optional.empty();
            }
        };
    }
}
