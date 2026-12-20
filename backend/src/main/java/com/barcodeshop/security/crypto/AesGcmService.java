package com.barcodeshop.security.crypto;

import com.barcodeshop.config.AppSecurityProperties;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * AES-256-GCM authenticated encryption service.
 * - Fresh 96-bit random IV per message
 * - 128-bit GCM authentication tag
 * - AAD binds HTTP method, path, (response status), timestamp, nonce, and keyId
 * - Timestamp skew validation + bounded nonce replay cache
 * - Supports zero-downtime key rotation via keyId
 */
@Service
public class AesGcmService {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32; // AES-256
    private static final int IV_BYTES = 12;  // 96-bit NIST recommended nonce
    private static final int TAG_BITS = 128;
    private static final int NONCE_BYTES = 16;

    private final SecureRandom secureRandom = new SecureRandom();
    private final String activeKeyId;
    private final Map<String, SecretKey> keyRing;
    private final long maxClockSkewMillis;
    private final NonceReplayCache replayCache;

    public AesGcmService(AppSecurityProperties properties) {
        AppSecurityProperties.Aes aes = properties.getAes();
        if (aes.getKeyBase64() == null || aes.getKeyBase64().isBlank()) {
            throw new IllegalStateException(
                    "APP_AES_KEY_BASE64 is required (Base64-encoded 32-byte AES-256 key). Refusing to start insecurely.");
        }
        this.activeKeyId = requireValidKeyId(aes.getKeyId());
        this.keyRing = new HashMap<>();
        this.keyRing.put(this.activeKeyId, decodeKey(aes.getKeyBase64(), this.activeKeyId));

        if (aes.getPreviousKeys() != null && !aes.getPreviousKeys().isBlank()) {
            for (String entry : aes.getPreviousKeys().split(",")) {
                String trimmed = entry.trim();
                if (trimmed.isEmpty()) continue;
                int sep = trimmed.indexOf(':');
                if (sep <= 0 || sep == trimmed.length() - 1) {
                    throw new IllegalStateException("Invalid APP_AES_PREVIOUS_KEYS entry format; expected keyId:base64Key");
                }
                String kid = requireValidKeyId(trimmed.substring(0, sep).trim());
                String keyB64 = trimmed.substring(sep + 1).trim();
                this.keyRing.put(kid, decodeKey(keyB64, kid));
            }
        }

        this.maxClockSkewMillis = aes.getMaxClockSkewSeconds() * 1000L;
        this.replayCache = new NonceReplayCache(aes.getMaxClockSkewSeconds(), aes.getNonceCacheMaxSize());
    }

    public EncryptedEnvelope encryptForRequest(String method, String path, byte[] plaintext) {
        return encryptInternal(method, path, null, plaintext);
    }

    public EncryptedEnvelope encryptForResponse(String method, String path, int status, byte[] plaintext) {
        return encryptInternal(method, path, status, plaintext);
    }

    private EncryptedEnvelope encryptInternal(String method, String path, Integer status, byte[] plaintext) {
        try {
            byte[] iv = new byte[IV_BYTES];
            secureRandom.nextBytes(iv);

            byte[] nonceRaw = new byte[NONCE_BYTES];
            secureRandom.nextBytes(nonceRaw);
            String nonce = Base64.getEncoder().encodeToString(nonceRaw);
            long timestamp = Instant.now().toEpochMilli();

            byte[] aad = buildAad(method, path, status, timestamp, nonce, activeKeyId);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, keyRing.get(activeKeyId), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad);
            byte[] ciphertext = cipher.doFinal(plaintext);

            return new EncryptedEnvelope(
                    activeKeyId,
                    Base64.getEncoder().encodeToString(iv),
                    Base64.getEncoder().encodeToString(ciphertext),
                    timestamp,
                    nonce
            );
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Failed to encrypt payload", e);
        }
    }

    public byte[] decryptRequest(String method, String path, EncryptedEnvelope envelope) {
        return decryptInternal(method, path, null, envelope, true);
    }

    public byte[] decryptResponse(String method, String path, int status, EncryptedEnvelope envelope) {
        return decryptInternal(method, path, status, envelope, false);
    }

    private byte[] decryptInternal(String method, String path, Integer status, EncryptedEnvelope envelope, boolean checkReplay) {
        if (envelope == null
                || isBlank(envelope.keyId())
                || isBlank(envelope.iv())
                || isBlank(envelope.ciphertext())
                || isBlank(envelope.nonce())) {
            throw new CryptoException("Malformed encrypted envelope");
        }

        SecretKey key = keyRing.get(envelope.keyId());
        if (key == null) {
            throw new CryptoException("Unknown encryption keyId");
        }

        long now = Instant.now().toEpochMilli();
        if (Math.abs(now - envelope.timestamp()) > maxClockSkewMillis) {
            throw new CryptoException("Encrypted envelope timestamp expired or out of skew window");
        }

        byte[] iv;
        byte[] ciphertext;
        byte[] nonceRaw;
        try {
            iv = Base64.getDecoder().decode(envelope.iv());
            ciphertext = Base64.getDecoder().decode(envelope.ciphertext());
            nonceRaw = Base64.getDecoder().decode(envelope.nonce());
        } catch (IllegalArgumentException e) {
            throw new CryptoException("Invalid Base64 in encrypted envelope", e);
        }

        if (iv.length != IV_BYTES || nonceRaw.length < 12 || nonceRaw.length > 64 || ciphertext.length < (TAG_BITS / 8)) {
            throw new CryptoException("Invalid IV, nonce, or ciphertext length");
        }

        byte[] aad = buildAad(method, path, status, envelope.timestamp(), envelope.nonce(), envelope.keyId());
        byte[] plaintext;
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad);
            plaintext = cipher.doFinal(ciphertext);
        } catch (GeneralSecurityException e) {
            throw new CryptoException("AES-GCM decryption or authentication tag verification failed", e);
        }

        // Only consume nonce AFTER GCM tag verification succeeds so random bad requests cannot pollute replay cache
        if (checkReplay) {
            String replayKey = envelope.keyId() + ":" + envelope.nonce();
            if (!replayCache.registerIfFresh(replayKey)) {
                throw new CryptoException("Replay detected: nonce has already been used");
            }
        }
        return plaintext;
    }

    public static byte[] buildAad(String method, String path, Integer status, long timestamp, String nonce, String keyId) {
        String normalizedMethod = method == null ? "" : method.toUpperCase();
        String normalizedPath = path == null ? "" : path;
        String aadStr = status == null
                ? String.join("|", "REQ", normalizedMethod, normalizedPath, String.valueOf(timestamp), nonce, keyId)
                : String.join("|", "RES", normalizedMethod, normalizedPath, String.valueOf(status), String.valueOf(timestamp), nonce, keyId);
        return aadStr.getBytes(StandardCharsets.UTF_8);
    }

    private static SecretKey decodeKey(String base64Key, String keyId) {
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("AES key for keyId '" + keyId + "' is not valid Base64", e);
        }
        if (raw.length != KEY_BYTES) {
            throw new IllegalStateException("AES key for keyId '" + keyId + "' must be exactly 32 bytes (256 bits), got " + raw.length);
        }
        return new SecretKeySpec(raw, "AES");
    }

    private static String requireValidKeyId(String keyId) {
        if (isBlank(keyId) || !keyId.matches("^[A-Za-z0-9._-]{1,32}$")) {
            throw new IllegalStateException("Invalid AES keyId format");
        }
        return keyId;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public static class CryptoException extends RuntimeException {
        public CryptoException(String message) {
            super(message);
        }

        public CryptoException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
