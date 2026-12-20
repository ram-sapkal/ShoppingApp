package com.barcodeshop.security.crypto;

import com.barcodeshop.config.AppSecurityProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Helper CLI utility to generate AES-256 / JWT-HS512 keys and encrypt/decrypt API envelopes for testing.
 * Usage:
 *   genkeys
 *   encrypt <keyBase64> <keyId> <METHOD> <PATH> <jsonPlaintext>
 *   encrypt-query <keyBase64> <keyId> <METHOD> <PATH> <queryString>
 *   decrypt-response <keyBase64> <keyId> <METHOD> <PATH> <STATUS> <envelopeJson>
 */
public class CryptoCliTool {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || "genkeys".equalsIgnoreCase(args[0])) {
            SecureRandom rng = new SecureRandom();
            byte[] aesKey = new byte[32];
            byte[] jwtSecret = new byte[64];
            rng.nextBytes(aesKey);
            rng.nextBytes(jwtSecret);
            System.out.println("APP_AES_KEY_BASE64=" + Base64.getEncoder().encodeToString(aesKey));
            System.out.println("APP_JWT_SECRET_BASE64=" + Base64.getEncoder().encodeToString(jwtSecret));
            return;
        }

        String cmd = args[0].toLowerCase();
        if ("encrypt".equals(cmd) && args.length == 6) {
            AesGcmService svc = createService(args[1], args[2]);
            EncryptedEnvelope env = svc.encryptForRequest(args[3], args[4], args[5].getBytes(StandardCharsets.UTF_8));
            System.out.println(MAPPER.writeValueAsString(env));
        } else if ("encrypt-query".equals(cmd) && args.length == 6) {
            AesGcmService svc = createService(args[1], args[2]);
            EncryptedEnvelope env = svc.encryptForRequest(args[3], args[4], args[5].getBytes(StandardCharsets.UTF_8));
            System.out.println(Base64.getEncoder().encodeToString(MAPPER.writeValueAsBytes(env)));
        } else if ("decrypt-response".equals(cmd) && args.length == 7) {
            AesGcmService svc = createService(args[1], args[2]);
            EncryptedEnvelope env = MAPPER.readValue(args[6], EncryptedEnvelope.class);
            byte[] plain = svc.decryptResponse(args[3], args[4], Integer.parseInt(args[5]), env);
            System.out.println(new String(plain, StandardCharsets.UTF_8));
        } else {
            throw new IllegalArgumentException("Invalid arguments. See javadoc in CryptoCliTool.");
        }
    }

    private static AesGcmService createService(String keyB64, String keyId) {
        AppSecurityProperties props = new AppSecurityProperties();
        props.getAes().setKeyBase64(keyB64);
        props.getAes().setKeyId(keyId);
        return new AesGcmService(props);
    }
}
