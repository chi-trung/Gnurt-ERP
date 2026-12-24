package com.gnurt.erp.modules.inventory.application;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Field-level visibility helper: only holders of {@code inventory:cost:read} may see
 * moving average cost / unit cost values (docs/01-domain-overview.md §4).
 */
public final class CostVisibility {

    public static final String AUTHORITY = "inventory:cost:read";

    private CostVisibility() {
    }

    public static boolean canReadCost() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> AUTHORITY.equals(authority.getAuthority()));
    }
}
