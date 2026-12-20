package com.barcodeshop.security;

import com.barcodeshop.config.AppSecurityProperties;
import com.barcodeshop.domain.enums.Role;
import com.barcodeshop.security.jwt.AuthUserPrincipal;
import com.barcodeshop.security.jwt.JwtService;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static String randomSecret64B() {
        byte[] b = new byte[64];
        new SecureRandom().nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    private static JwtService newService(String secretB64, String issuer, String audience) {
        AppSecurityProperties props = new AppSecurityProperties();
        props.getJwt().setSecretBase64(secretB64);
        props.getJwt().setIssuer(issuer);
        props.getJwt().setAudience(audience);
        return new JwtService(props);
    }

    @Test
    void validTokenRoundTripPreservesClaims() {
        JwtService svc = newService(randomSecret64B(), "issuer-a", "aud-a");
        UUID id = UUID.randomUUID();
        String token = svc.generateAccessToken(id, "admin@shop.local", Role.ADMIN);

        AuthUserPrincipal parsed = svc.parseAndValidateAccessToken(token);
        assertEquals(id, parsed.userId());
        assertEquals("admin@shop.local", parsed.email());
        assertEquals(Role.ADMIN, parsed.role());
    }

    @Test
    void rejectsTamperedOrWrongAudienceToken() {
        String secret = randomSecret64B();
        JwtService issuer = newService(secret, "issuer-a", "aud-a");
        JwtService otherAud = newService(secret, "issuer-a", "aud-b");

        String token = issuer.generateAccessToken(UUID.randomUUID(), "client@shop.local", Role.CLIENT);
        assertThrows(JwtException.class, () -> otherAud.parseAndValidateAccessToken(token));
        assertThrows(JwtException.class, () -> issuer.parseAndValidateAccessToken(token + "x"));
    }

    @Test
    void rejectsShortSecretOnStartup() {
        String weak = Base64.getEncoder().encodeToString(new byte[32]); // < 64 bytes for HS512
        assertThrows(IllegalStateException.class, () -> newService(weak, "i", "a"));
    }
}
