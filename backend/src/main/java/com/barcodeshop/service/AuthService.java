package com.barcodeshop.service;

import com.barcodeshop.config.AppSecurityProperties;
import com.barcodeshop.domain.entity.RefreshToken;
import com.barcodeshop.domain.entity.User;
import com.barcodeshop.domain.enums.Role;
import com.barcodeshop.dto.AuthDtos;
import com.barcodeshop.exception.ApiException;
import com.barcodeshop.repository.RefreshTokenRepository;
import com.barcodeshop.repository.UserRepository;
import com.barcodeshop.security.jwt.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class AuthService {

    private static final int REFRESH_TOKEN_BYTES = 48;
    private final SecureRandom secureRandom = new SecureRandom();

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditLogService auditLogService;
    private final AppSecurityProperties properties;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AuditLogService auditLogService,
                       AppSecurityProperties properties) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditLogService = auditLogService;
        this.properties = properties;
    }

    @Transactional
    public AuthDtos.TokenResponse registerClient(AuthDtos.RegisterRequest req, String clientIp) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            // Avoid overly specific enumeration details while returning conflict status
            throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_EXISTS", "Unable to register with the provided email.");
        }

        User user = new User();
        user.setFullName(req.fullName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        // Role is ALWAYS forced to CLIENT on public registration — never trust client input
        user.setRole(Role.CLIENT);
        user.setActive(true);
        user = userRepository.save(user);

        auditLogService.record(user.getId(), "REGISTER", "users/" + user.getId(), clientIp, "SUCCESS", "Client account registered");
        return issueTokenPair(user);
    }

    @Transactional
    public AuthDtos.TokenResponse login(AuthDtos.LoginRequest req, String clientIp) {
        String email = req.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);

        if (user == null) {
            auditLogService.record(null, "LOGIN", "auth/login", clientIp, "FAILURE", "Unknown email");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password.");
        }

        Instant now = Instant.now();
        if (!user.isActive()) {
            auditLogService.record(user.getId(), "LOGIN", "auth/login", clientIp, "DENIED", "Inactive account");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password.");
        }
        if (user.getLockedUntil() != null && now.isBefore(user.getLockedUntil())) {
            auditLogService.record(user.getId(), "LOGIN", "auth/login", clientIp, "DENIED", "Account temporarily locked");
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED", "Account is temporarily locked due to failed attempts.");
        }

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= properties.getAuth().getMaxFailedAttempts()) {
                user.setLockedUntil(now.plus(Duration.ofMinutes(properties.getAuth().getLockoutMinutes())));
                user.setFailedLoginAttempts(0);
            }
            userRepository.save(user);
            auditLogService.record(user.getId(), "LOGIN", "auth/login", clientIp, "FAILURE", "Invalid password");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password.");
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        auditLogService.record(user.getId(), "LOGIN", "auth/login", clientIp, "SUCCESS", "Role=" + user.getRole());
        return issueTokenPair(user);
    }

    @Transactional
    public AuthDtos.TokenResponse refresh(AuthDtos.RefreshRequest req, String clientIp) {
        String presentedHash = sha256Hex(req.refreshToken().trim());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(presentedHash)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Invalid or expired refresh token."));

        Instant now = Instant.now();
        if (existing.getRevokedAt() != null) {
            // Token reuse detected! Revoke ALL active refresh tokens for this user immediately.
            refreshTokenRepository.revokeAllForUser(existing.getUser().getId(), now);
            auditLogService.record(existing.getUser().getId(), "REFRESH_REUSE_DETECTED", "auth/refresh",
                    clientIp, "DENIED", "Revoked all refresh tokens due to reused token");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "TOKEN_REUSED", "Refresh token was already used. Please log in again.");
        }
        if (now.isAfter(existing.getExpiresAt()) || !existing.getUser().isActive()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Invalid or expired refresh token.");
        }

        String newRawRefresh = generateOpaqueToken();
        String newHash = sha256Hex(newRawRefresh);

        existing.setRevokedAt(now);
        existing.setReplacedByHash(newHash);
        refreshTokenRepository.save(existing);

        RefreshToken next = new RefreshToken();
        next.setUser(existing.getUser());
        next.setTokenHash(newHash);
        next.setExpiresAt(now.plus(Duration.ofDays(properties.getJwt().getRefreshTokenDays())));
        refreshTokenRepository.save(next);

        User user = existing.getUser();
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), user.getRole());
        return new AuthDtos.TokenResponse(
                accessToken,
                newRawRefresh,
                "Bearer",
                jwtService.getAccessTokenExpiresInSeconds(),
                toProfile(user)
        );
    }

    @Transactional
    public void logout(UUID userId, AuthDtos.LogoutRequest req, String clientIp) {
        Instant now = Instant.now();
        if (req != null && req.refreshToken() != null && !req.refreshToken().isBlank()) {
            String hash = sha256Hex(req.refreshToken().trim());
            refreshTokenRepository.findByTokenHash(hash).ifPresent(rt -> {
                if (rt.getUser().getId().equals(userId) && rt.getRevokedAt() == null) {
                    rt.setRevokedAt(now);
                    refreshTokenRepository.save(rt);
                }
            });
        } else {
            refreshTokenRepository.revokeAllForUser(userId, now);
        }
        auditLogService.record(userId, "LOGOUT", "auth/logout", clientIp, "SUCCESS", "Token revoked");
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserProfileResponse getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));
        return toProfile(user);
    }

    private AuthDtos.TokenResponse issueTokenPair(User user) {
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), user.getRole());
        String rawRefresh = generateOpaqueToken();

        RefreshToken rt = new RefreshToken();
        rt.setUser(user);
        rt.setTokenHash(sha256Hex(rawRefresh));
        rt.setExpiresAt(Instant.now().plus(Duration.ofDays(properties.getJwt().getRefreshTokenDays())));
        refreshTokenRepository.save(rt);

        return new AuthDtos.TokenResponse(
                accessToken,
                rawRefresh,
                "Bearer",
                jwtService.getAccessTokenExpiresInSeconds(),
                toProfile(user)
        );
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static AuthDtos.UserProfileResponse toProfile(User user) {
        return new AuthDtos.UserProfileResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole());
    }
}
