package com.gnurt.erp.modules.identity.application;

import com.gnurt.erp.modules.identity.api.dto.AuthDtos.AuthResponse;
import com.gnurt.erp.modules.identity.api.dto.AuthDtos.LoginRequest;
import com.gnurt.erp.modules.identity.api.dto.AuthDtos.UserProfileResponse;
import com.gnurt.erp.modules.identity.application.mapper.UserMapper;
import com.gnurt.erp.modules.identity.domain.RefreshToken;
import com.gnurt.erp.modules.identity.domain.User;
import com.gnurt.erp.modules.identity.infrastructure.RefreshTokenRepository;
import com.gnurt.erp.modules.identity.infrastructure.UserRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.security.JwtService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Login, refresh-token rotation and logout (docs/design/issue-4-jwt-authentication-api.md).
 * Passwords and tokens are never logged.
 */
@Service
public class AuthService {

    private static final int REFRESH_TOKEN_BYTES = 32;

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final ApplicationEventPublisher events;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       UserMapper userMapper,
                       ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.events = events;
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findWithRolesByEmail(request.email().trim())
                .orElseThrow(this::invalidCredentials);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        if (user.isLocked()) {
            throw new AppException(ErrorCode.FORBIDDEN, "Account is locked. Contact your administrator.");
        }

        user.recordLogin(Instant.now());

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("email", user.getEmail());
        events.publishEvent(new AuditLogEvent(user.getId(), user.getEmail(), "LOGIN", "USER", user.getId(),
                user.getEmail(), null, after, null));

        return issueTokens(user);
    }

    // noRollbackFor: the token-family revocation on reuse must survive the 401 we throw.
    @Transactional(noRollbackFor = AppException.class)
    public AuthResponse refresh(String rawRefreshToken) {
        Instant now = Instant.now();
        RefreshToken token = refreshTokenRepository.findByTokenHash(hash(rawRefreshToken))
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED, "Invalid refresh token"));

        if (token.isRevoked()) {
            // Reuse of an already rotated token signals theft: revoke the whole family.
            refreshTokenRepository.revokeAllActiveForUser(token.getUser().getId(), now);
            throw new AppException(ErrorCode.UNAUTHORIZED, "Refresh token has already been used");
        }
        if (token.isExpired(now)) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Refresh token has expired");
        }
        if (token.getUser().isLocked()) {
            refreshTokenRepository.revokeAllActiveForUser(token.getUser().getId(), now);
            throw new AppException(ErrorCode.UNAUTHORIZED, "Account is locked");
        }

        token.revoke(now);
        return issueTokens(token.getUser());
    }

    @Transactional
    public void logout(UUID userId, String rawRefreshToken) {
        Instant now = Instant.now();
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenRepository.revokeByTokenHash(hash(rawRefreshToken), now);
        } else {
            refreshTokenRepository.revokeAllActiveForUser(userId, now);
        }
        events.publishEvent(AuditLogEvent.of("LOGOUT", "USER", userId, null, null, null));
    }

    @Transactional(readOnly = true)
    public UserProfileResponse currentUser(UUID userId) {
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        return userMapper.toProfile(user);
    }

    private AuthResponse issueTokens(User user) {
        JwtService.IssuedAccessToken accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = generateOpaqueToken();
        Instant refreshExpiry = Instant.now().plus(jwtService.refreshTokenTtl());
        refreshTokenRepository.save(new RefreshToken(user, hash(rawRefreshToken), refreshExpiry));
        return new AuthResponse("Bearer", accessToken.token(), accessToken.expiresInSeconds(),
                rawRefreshToken, userMapper.toProfile(user));
    }

    private AppException invalidCredentials() {
        return new AppException(ErrorCode.UNAUTHORIZED, "Invalid email or password");
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Refresh tokens are stored only as SHA-256 hashes. */
    private String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }
}
