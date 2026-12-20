package com.barcodeshop.security.crypto;

import com.barcodeshop.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Set;

/**
 * LOCAL TESTING ONLY helper endpoints to encrypt/decrypt AES-256-GCM envelopes from Postman.
 * Double-guarded: requires BOTH Spring profile "local" AND app.security.debug-crypto-endpoints.enabled=true,
 * and rejects any non-loopback client IP. Never enable in staging or production!
 */
@RestController
@RequestMapping("/debug/crypto")
@Profile("local")
@ConditionalOnProperty(name = "app.security.debug-crypto-endpoints.enabled", havingValue = "true")
public class LocalCryptoDebugController {

    private static final Logger log = LoggerFactory.getLogger(LocalCryptoDebugController.class);
    private static final Set<String> LOOPBACK_IPS = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");

    private final AesGcmService aesGcmService;
    private final ObjectMapper objectMapper;

    public LocalCryptoDebugController(AesGcmService aesGcmService, ObjectMapper objectMapper) {
        this.aesGcmService = aesGcmService;
        this.objectMapper = objectMapper;
        log.warn("LOCAL ONLY: /debug/crypto/** helper endpoints are ENABLED (loopback only). NEVER enable in production!");
    }

    @Bean
    @Order(1)
    public SecurityFilterChain localCryptoDebugFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher("/debug/crypto/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
    }

    @PostMapping("/encrypt")
    public ResponseEntity<EncryptedEnvelope> encryptBody(@RequestBody EncryptRequest req,
                                                         HttpServletRequest httpReq) throws Exception {
        requireLoopback(httpReq);
        if (req == null || isBlank(req.method()) || isBlank(req.path()) || req.payload() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DEBUG_REQUEST",
                    "method, path, and payload are required.");
        }
        byte[] plaintext = req.payload().isTextual()
                ? req.payload().asText().getBytes(StandardCharsets.UTF_8)
                : objectMapper.writeValueAsBytes(req.payload());
        return ResponseEntity.ok(aesGcmService.encryptForRequest(req.method(), req.path(), plaintext));
    }

    @PostMapping("/encrypt-query")
    public ResponseEntity<Map<String, String>> encryptQuery(@RequestBody EncryptQueryRequest req,
                                                            HttpServletRequest httpReq) throws Exception {
        requireLoopback(httpReq);
        if (req == null || isBlank(req.method()) || isBlank(req.path()) || req.query() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DEBUG_REQUEST",
                    "method, path, and query are required.");
        }
        EncryptedEnvelope env = aesGcmService.encryptForRequest(
                req.method(), req.path(), req.query().getBytes(StandardCharsets.UTF_8));
        String headerValue = Base64.getEncoder().encodeToString(objectMapper.writeValueAsBytes(env));
        return ResponseEntity.ok(Map.of(
                "headerName", AesEncryptionFilter.ENCRYPTED_QUERY_HEADER,
                "headerValue", headerValue
        ));
    }

    @PostMapping("/decrypt-response")
    public ResponseEntity<Object> decryptResponse(@RequestBody DecryptResponseRequest req,
                                                  HttpServletRequest httpReq) {
        requireLoopback(httpReq);
        if (req == null || isBlank(req.method()) || isBlank(req.path()) || req.envelope() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DEBUG_REQUEST",
                    "method, path, status, and envelope are required.");
        }
        byte[] plain;
        try {
            plain = aesGcmService.decryptResponse(req.method(), req.path(), req.status(), req.envelope());
        } catch (AesGcmService.CryptoException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DECRYPT_FAILED", e.getMessage());
        }
        String text = new String(plain, StandardCharsets.UTF_8);
        try {
            return ResponseEntity.ok(objectMapper.readValue(text, JsonNode.class));
        } catch (Exception e) {
            return ResponseEntity.ok(Map.of("plaintext", text));
        }
    }

    private static void requireLoopback(HttpServletRequest req) {
        String ip = req.getRemoteAddr();
        if (ip == null || !LOOPBACK_IPS.contains(ip)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "LOCALHOST_ONLY",
                    "Debug crypto endpoints are restricted to localhost only.");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public record EncryptRequest(String method, String path, JsonNode payload) {}
    public record EncryptQueryRequest(String method, String path, String query) {}
    public record DecryptResponseRequest(String method, String path, int status, EncryptedEnvelope envelope) {}
}
