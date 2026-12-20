package com.barcodeshop.security.crypto;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.time.Duration;

/**
 * Bounded TTL cache preventing AES-GCM envelope replay attacks without risking OOM.
 */
public class NonceReplayCache {

    private final Cache<String, Boolean> seenNonces;

    public NonceReplayCache(long maxClockSkewSeconds, long maxEntries) {
        // Keep nonces slightly longer than 2x skew window so expired entries cannot replay
        Duration ttl = Duration.ofSeconds(Math.max(60, maxClockSkewSeconds * 2 + 60));
        this.seenNonces = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(Math.max(1_000, maxEntries))
                .build();
    }

    /**
     * @return true if nonce was fresh and recorded; false if it was already seen (replay).
     */
    public boolean registerIfFresh(String nonceKey) {
        return seenNonces.asMap().putIfAbsent(nonceKey, Boolean.TRUE) == null;
    }
}
