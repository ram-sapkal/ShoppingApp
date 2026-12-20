package com.barcodeshop.security.jwt;

import com.barcodeshop.config.AppSecurityProperties;
import com.barcodeshop.domain.enums.Role;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

/**
 * HS512-signed JWT access token service with strict issuer, audience, expiry, and role claim checks.
 */
@Service
public class JwtService {

    private static final int MIN_SECRET_BYTES = 64; // HS512 requires >= 512-bit key

    private final SecretKey signingKey;
    private final String issuer;
    private final String audience;
    private final Duration accessTokenTtl;
    private final JwtParser jwtParser;

    public JwtService(AppSecurityProperties properties) {
        AppSecurityProperties.Jwt jwt = properties.getJwt();
        if (jwt.getSecretBase64() == null || jwt.getSecretBase64().isBlank()) {
            throw new IllegalStateException(
                    "APP_JWT_SECRET_BASE64 is required (Base64-encoded >= 64-byte secret for HS512). Refusing to start insecurely.");
        }
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(jwt.getSecretBase64().trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("APP_JWT_SECRET_BASE64 is not valid Base64", e);
        }
        if (raw.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("APP_JWT_SECRET_BASE64 must decode to at least 64 bytes for HS512, got " + raw.length);
        }

        this.signingKey = Keys.hmacShaKeyFor(raw);
        this.issuer = jwt.getIssuer();
        this.audience = jwt.getAudience();
        this.accessTokenTtl = Duration.ofMinutes(Math.max(1, jwt.getAccessTokenMinutes()));
        this.jwtParser = Jwts.parser()
                .verifyWith(this.signingKey)
                .requireIssuer(this.issuer)
                .requireAudience(this.audience)
                .clockSkewSeconds(30)
                .build();
    }

    public String generateAccessToken(UUID userId, String email, Role role) {
        Instant now = Instant.now();
        Instant expiry = now.plus(accessTokenTtl);
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .audience().add(audience).and()
                .subject(userId.toString())
                .claim("email", email)
                .claim("role", role.name())
                .claim("typ", "access")
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey, Jwts.SIG.HS512)
                .compact();
    }

    public long getAccessTokenExpiresInSeconds() {
        return accessTokenTtl.toSeconds();
    }

    public AuthUserPrincipal parseAndValidateAccessToken(String token) {
        Claims claims = jwtParser.parseSignedClaims(token).getPayload();
        String typ = claims.get("typ", String.class);
        if (!"access".equals(typ)) {
            throw new JwtException("Invalid token type");
        }
        UUID userId = UUID.fromString(claims.getSubject());
        String email = claims.get("email", String.class);
        String roleStr = claims.get("role", String.class);
        if (email == null || email.isBlank() || roleStr == null) {
            throw new JwtException("Missing required token claims");
        }
        Role role = Role.valueOf(roleStr);
        return new AuthUserPrincipal(userId, email, role);
    }
}
