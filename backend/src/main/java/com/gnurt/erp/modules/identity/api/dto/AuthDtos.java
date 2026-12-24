package com.gnurt.erp.modules.identity.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Request / response payloads for /api/v1/auth (docs/design/issue-4-jwt-authentication-api.md).
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Email must be a valid address")
            String email,
            @NotBlank(message = "Password is required")
            String password) {
    }

    public record RefreshTokenRequest(
            @NotBlank(message = "Refresh token is required")
            String refreshToken) {
    }

    public record LogoutRequest(String refreshToken) {
    }

    public record UserProfileResponse(
            UUID id,
            String email,
            String fullName,
            String phone,
            UUID branchId,
            String branchCode,
            UUID departmentId,
            String status,
            Instant lastLoginAt,
            Set<String> roles,
            Set<String> permissions) {
    }

    public record AuthResponse(
            String tokenType,
            String accessToken,
            long expiresIn,
            String refreshToken,
            UserProfileResponse user) {
    }
}
