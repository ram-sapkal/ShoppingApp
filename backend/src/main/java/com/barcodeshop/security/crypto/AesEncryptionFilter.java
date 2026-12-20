package com.barcodeshop.security.crypto;

import com.barcodeshop.config.AppSecurityProperties;
import com.barcodeshop.dto.ApiErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Set;

/**
 * Outermost fail-closed AES-256-GCM filter for ALL /api/** endpoints.
 * - Rejects plaintext query strings on GET/DELETE/HEAD; requires X-Encrypted-Query header when passing params.
 * - Rejects plaintext bodies on POST/PUT/PATCH; requires valid AES-256-GCM EncryptedEnvelope JSON.
 * - Encrypts ALL /api/** responses (including 4xx/5xx error bodies) with fresh random 96-bit IV and AAD binding.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AesEncryptionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AesEncryptionFilter.class);
    public static final String ENCRYPTED_QUERY_HEADER = "X-Encrypted-Query";
    private static final Set<String> BODY_METHODS = Set.of("POST", "PUT", "PATCH");

    private final AesGcmService aesGcmService;
    private final ObjectMapper objectMapper;
    private final int maxEncryptedBodyBytes;

    public AesEncryptionFilter(AesGcmService aesGcmService,
                               ObjectMapper objectMapper,
                               AppSecurityProperties properties) {
        this.aesGcmService = aesGcmService;
        this.objectMapper = objectMapper;
        this.maxEncryptedBodyBytes = properties.getAes().getMaxEncryptedBodyBytes();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        // Only apply to API routes; allow CORS preflight OPTIONS without encrypted body
        return !path.startsWith("/api/") || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String method = request.getMethod().toUpperCase();
        String path = request.getRequestURI();

        HttpServletRequest processedRequest = request;

        // 1. Block plaintext query parameters; require encrypted header when sending parameters
        if (request.getQueryString() != null && !request.getQueryString().isBlank()) {
            writeEncryptedError(method, path, response, HttpServletResponse.SC_BAD_REQUEST,
                    "UNENCRYPTED_QUERY_REJECTED",
                    "Plaintext query parameters are forbidden. Send them encrypted in X-Encrypted-Query header.");
            return;
        }

        String encryptedQueryHeader = request.getHeader(ENCRYPTED_QUERY_HEADER);
        if (encryptedQueryHeader != null && !encryptedQueryHeader.isBlank()) {
            try {
                if (encryptedQueryHeader.length() > 16_384) {
                    writeEncryptedError(method, path, response, HttpServletResponse.SC_BAD_REQUEST,
                            "ENCRYPTED_QUERY_TOO_LARGE", "Encrypted query header exceeds allowed size.");
                    return;
                }
                byte[] envJson = Base64.getDecoder().decode(encryptedQueryHeader.trim());
                EncryptedEnvelope env = objectMapper.readValue(envJson, EncryptedEnvelope.class);
                byte[] decryptedQs = aesGcmService.decryptRequest(method, path, env);
                processedRequest = new EncryptedQueryRequestWrapper(
                        processedRequest, new String(decryptedQs, StandardCharsets.UTF_8));
            } catch (Exception e) {
                log.warn("Rejected invalid encrypted query header on {} {}", method, path);
                writeEncryptedError(method, path, response, HttpServletResponse.SC_BAD_REQUEST,
                        "INVALID_ENCRYPTED_QUERY", "Invalid, expired, tampered, or replayed encrypted query.");
                return;
            }
        }

        // 2. Decrypt request body on body-bearing methods (fail-closed)
        if (BODY_METHODS.contains(method)) {
            byte[] rawBody = readBoundedBytes(request.getInputStream(), maxEncryptedBodyBytes);
            if (rawBody == null) {
                writeEncryptedError(method, path, response, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE,
                        "PAYLOAD_TOO_LARGE", "Encrypted request payload exceeds maximum allowed size.");
                return;
            }
            if (rawBody.length == 0) {
                writeEncryptedError(method, path, response, HttpServletResponse.SC_BAD_REQUEST,
                        "MISSING_ENCRYPTED_BODY", "An AES-256-GCM encrypted JSON envelope is required.");
                return;
            }
            try {
                EncryptedEnvelope env = objectMapper.readValue(rawBody, EncryptedEnvelope.class);
                byte[] decryptedBody = aesGcmService.decryptRequest(method, path, env);
                processedRequest = new CachedBodyHttpServletRequest(
                        processedRequest, decryptedBody, MediaType.APPLICATION_JSON_VALUE);
            } catch (Exception e) {
                log.warn("Rejected invalid encrypted request body on {} {}", method, path);
                writeEncryptedError(method, path, response, HttpServletResponse.SC_BAD_REQUEST,
                        "INVALID_ENCRYPTED_PAYLOAD", "Invalid, expired, tampered, or replayed encrypted request payload.");
                return;
            }
        }

        // 3. Wrap response so EVERY API response (success or error) is AES-256-GCM encrypted
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        try {
            filterChain.doFilter(processedRequest, wrappedResponse);
        } finally {
            encryptAndFlushResponse(method, path, response, wrappedResponse);
        }
    }

    private void encryptAndFlushResponse(String method,
                                         String path,
                                         HttpServletResponse originalResponse,
                                         ContentCachingResponseWrapper wrappedResponse) throws IOException {
        if (originalResponse.isCommitted()) {
            return;
        }
        int status = wrappedResponse.getStatus();
        byte[] plainBytes = wrappedResponse.getContentAsByteArray();

        // Always emit an encrypted envelope (even for empty 204/no-body responses use empty JSON object or keep 204)
        byte[] payloadToEncrypt = plainBytes.length > 0 ? plainBytes : "{}".getBytes(StandardCharsets.UTF_8);
        EncryptedEnvelope envelope = aesGcmService.encryptForResponse(method, path, status, payloadToEncrypt);
        byte[] envelopeJson = objectMapper.writeValueAsBytes(envelope);

        originalResponse.resetBuffer();
        originalResponse.setStatus(status);
        originalResponse.setContentType(MediaType.APPLICATION_JSON_VALUE);
        originalResponse.setCharacterEncoding(StandardCharsets.UTF_8.name());
        originalResponse.setHeader("X-Content-Type-Options", "nosniff");
        originalResponse.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, private");
        originalResponse.setContentLength(envelopeJson.length);
        originalResponse.getOutputStream().write(envelopeJson);
        originalResponse.getOutputStream().flush();
    }

    private void writeEncryptedError(String method,
                                     String path,
                                     HttpServletResponse response,
                                     int status,
                                     String code,
                                     String message) throws IOException {
        byte[] errorJson = objectMapper.writeValueAsBytes(ApiErrorResponse.of(code, message, null));
        EncryptedEnvelope envelope = aesGcmService.encryptForResponse(method, path, status, errorJson);
        byte[] envelopeJson = objectMapper.writeValueAsBytes(envelope);

        response.resetBuffer();
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, private");
        response.setContentLength(envelopeJson.length);
        response.getOutputStream().write(envelopeJson);
        response.getOutputStream().flush();
    }

    private static byte[] readBoundedBytes(InputStream is, int maxBytes) throws IOException {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = is.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                return null;
            }
            baos.write(buffer, 0, read);
        }
        return baos.toByteArray();
    }
}
