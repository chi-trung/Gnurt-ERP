package com.gnurt.erp.modules.identity.api;

import com.gnurt.erp.modules.identity.api.dto.AuthDtos.AuthResponse;
import com.gnurt.erp.modules.identity.api.dto.AuthDtos.LoginRequest;
import com.gnurt.erp.modules.identity.api.dto.AuthDtos.LogoutRequest;
import com.gnurt.erp.modules.identity.api.dto.AuthDtos.RefreshTokenRequest;
import com.gnurt.erp.modules.identity.api.dto.AuthDtos.UserProfileResponse;
import com.gnurt.erp.modules.identity.application.AuthService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Login, refresh rotation, logout and current user")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with email and password and receive access + refresh tokens")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate the refresh token and issue a new token pair")
    public ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ApiResponse.ok(authService.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke the given refresh token (or all active tokens when omitted)")
    public ApiResponse<Void> logout(Authentication authentication,
                                    @RequestBody(required = false) LogoutRequest request) {
        UUID userId = UUID.fromString(authentication.getName());
        authService.logout(userId, request == null ? null : request.refreshToken());
        return ApiResponse.ok(null, "Logged out");
    }

    @GetMapping("/me")
    @Operation(summary = "Current user profile with roles and permissions")
    public ApiResponse<UserProfileResponse> me(Authentication authentication) {
        UUID userId = UUID.fromString(authentication.getName());
        return ApiResponse.ok(authService.currentUser(userId));
    }
}
