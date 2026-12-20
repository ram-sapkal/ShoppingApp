package com.barcodeshop.security.ratelimit;

import com.barcodeshop.config.AppSecurityProperties;
import com.barcodeshop.dto.ApiErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded per-IP fixed-window rate limiter with stricter buckets for auth and image upload routes.
 * Note: uses request.getRemoteAddr() — configure server.forward-headers-strategy behind a trusted proxy only.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final int generalPerMinute;
    private final int authPerMinute;
    private final int uploadPerMinute;
    private final Cache<String, WindowCounter> buckets;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(AppSecurityProperties properties, ObjectMapper objectMapper) {
        AppSecurityProperties.RateLimit rl = properties.getRateLimit();
        this.generalPerMinute = rl.getGeneralPerMinute();
        this.authPerMinute = rl.getAuthPerMinute();
        this.uploadPerMinute = rl.getUploadPerMinute();
        this.objectMapper = objectMapper;
        this.buckets = Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofMinutes(2))
                .maximumSize(Math.max(1_000, rl.getMaxTrackedClients()))
                .build();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/") || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        String bucketType;
        int limit;

        if (path.startsWith("/api/v1/auth/")) {
            bucketType = "AUTH";
            limit = authPerMinute;
        } else if (path.contains("/images") && "POST".equalsIgnoreCase(request.getMethod())) {
            bucketType = "UPLOAD";
            limit = uploadPerMinute;
        } else {
            bucketType = "GEN";
            limit = generalPerMinute;
        }

        String clientIp = request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
        String key = bucketType + ":" + clientIp;
        long currentMinute = Instant.now().getEpochSecond() / 60;

        WindowCounter counter = buckets.get(key, k -> new WindowCounter(currentMinute));
        if (!counter.tryAcquire(currentMinute, limit)) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setHeader("Retry-After", "60");
            byte[] body = objectMapper.writeValueAsBytes(
                    ApiErrorResponse.of("RATE_LIMIT_EXCEEDED", "Too many requests. Please try again later.", null));
            response.getOutputStream().write(body);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static final class WindowCounter {
        private volatile long windowMinute;
        private final AtomicInteger count = new AtomicInteger(0);

        WindowCounter(long minute) {
            this.windowMinute = minute;
        }

        synchronized boolean tryAcquire(long currentMinute, int limit) {
            if (currentMinute != windowMinute) {
                windowMinute = currentMinute;
                count.set(0);
            }
            return count.incrementAndGet() <= limit;
        }
    }
}
