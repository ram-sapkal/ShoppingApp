package com.barcodeshop.security;

import com.barcodeshop.config.AppSecurityProperties;
import com.barcodeshop.security.crypto.AesGcmService;
import com.barcodeshop.security.crypto.EncryptedEnvelope;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class AesGcmServiceTest {

    private static String randomKeyB64() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }

    private static AesGcmService newService(String keyB64, String keyId, String prevKeys) {
        AppSecurityProperties props = new AppSecurityProperties();
        props.getAes().setKeyBase64(keyB64);
        props.getAes().setKeyId(keyId);
        props.getAes().setPreviousKeys(prevKeys == null ? "" : prevKeys);
        props.getAes().setMaxClockSkewSeconds(300);
        return new AesGcmService(props);
    }

    @Test
    void roundTripRequestAndResponseSucceedsWithRandomIvs() {
        String key = randomKeyB64();
        AesGcmService svc = newService(key, "v1", null);
        byte[] payload = "{\"email\":\"a@b.com\"}".getBytes(StandardCharsets.UTF_8);

        EncryptedEnvelope env1 = svc.encryptForRequest("POST", "/api/v1/auth/login", payload);
        EncryptedEnvelope env2 = svc.encryptForRequest("POST", "/api/v1/auth/login", payload);

        assertNotEquals(env1.iv(), env2.iv(), "Each envelope must use a fresh random IV");
        assertNotEquals(env1.ciphertext(), env2.ciphertext(), "Identical plaintext must yield different ciphertext");

        assertArrayEquals(payload, svc.decryptRequest("POST", "/api/v1/auth/login", env1));

        EncryptedEnvelope resEnv = svc.encryptForResponse("POST", "/api/v1/auth/login", 200, payload);
        assertArrayEquals(payload, svc.decryptResponse("POST", "/api/v1/auth/login", 200, resEnv));
    }

    @Test
    void rejectsTamperedCiphertext() {
        AesGcmService svc = newService(randomKeyB64(), "v1", null);
        EncryptedEnvelope env = svc.encryptForRequest("POST", "/api/v1/admin/products", "{}".getBytes(StandardCharsets.UTF_8));
        byte[] ct = Base64.getDecoder().decode(env.ciphertext());
        ct[0] ^= 0x01; // Flip 1 bit
        EncryptedEnvelope tampered = new EncryptedEnvelope(
                env.keyId(), env.iv(), Base64.getEncoder().encodeToString(ct), env.timestamp(), env.nonce());

        assertThrows(AesGcmService.CryptoException.class,
                () -> svc.decryptRequest("POST", "/api/v1/admin/products", tampered));
    }

    @Test
    void rejectsCrossEndpointSwapViaAad() {
        AesGcmService svc = newService(randomKeyB64(), "v1", null);
        EncryptedEnvelope env = svc.encryptForRequest("POST", "/api/v1/auth/login", "{}".getBytes(StandardCharsets.UTF_8));

        assertThrows(AesGcmService.CryptoException.class,
                () -> svc.decryptRequest("POST", "/api/v1/admin/brands", env));
        assertThrows(AesGcmService.CryptoException.class,
                () -> svc.decryptRequest("DELETE", "/api/v1/auth/login", env));
    }

    @Test
    void rejectsReplayedNonce() {
        AesGcmService svc = newService(randomKeyB64(), "v1", null);
        EncryptedEnvelope env = svc.encryptForRequest("POST", "/api/v1/auth/login", "{}".getBytes(StandardCharsets.UTF_8));

        svc.decryptRequest("POST", "/api/v1/auth/login", env);
        assertThrows(AesGcmService.CryptoException.class,
                () -> svc.decryptRequest("POST", "/api/v1/auth/login", env));
    }

    @Test
    void rejectsExpiredEnvelope() {
        AesGcmService svc = newService(randomKeyB64(), "v1", null);
        EncryptedEnvelope env = svc.encryptForRequest("POST", "/api/v1/auth/login", "{}".getBytes(StandardCharsets.UTF_8));
        long oldTs = Instant.now().minusSeconds(600).toEpochMilli();
        EncryptedEnvelope expired = new EncryptedEnvelope(env.keyId(), env.iv(), env.ciphertext(), oldTs, env.nonce());

        assertThrows(AesGcmService.CryptoException.class,
                () -> svc.decryptRequest("POST", "/api/v1/auth/login", expired));
    }

    @Test
    void supportsKeyRotation() {
        String oldKey = randomKeyB64();
        String newKey = randomKeyB64();
        AesGcmService oldSvc = newService(oldKey, "v1", null);
        AesGcmService rotatedSvc = newService(newKey, "v2", "v1:" + oldKey);

        byte[] data = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
        EncryptedEnvelope oldEnv = oldSvc.encryptForRequest("POST", "/api/v1/admin/brands", data);
        assertArrayEquals(data, rotatedSvc.decryptRequest("POST", "/api/v1/admin/brands", oldEnv));
    }

    @Test
    void rejectsShortKeyOnStartup() {
        String badKey = Base64.getEncoder().encodeToString(new byte[16]); // AES-128 rejected; AES-256 required
        assertThrows(IllegalStateException.class, () -> newService(badKey, "v1", null));
    }
}
