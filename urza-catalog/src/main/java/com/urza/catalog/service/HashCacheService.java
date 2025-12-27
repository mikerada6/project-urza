package com.urza.catalog.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/**
 * Service for caching content hashes to avoid redundant database lookups.
 * Uses Caffeine for high-performance in-memory caching.
 */
@Slf4j
@Service
public class HashCacheService {

    // Cache: oracleId -> contentHash
    private final Cache<UUID, String> cardHashCache;

    // Cache: printingId (printingId) -> contentHash
    private final Cache<UUID, String> printingHashCache;

    public HashCacheService() {
        // Card cache: 100K entries, expire after 1 hour
        this.cardHashCache = Caffeine.newBuilder()
                .maximumSize(100_000)
                .expireAfterWrite(Duration.ofHours(1))
                .recordStats()
                .build();

        // Printing cache: 500K entries, expire after 1 hour
        this.printingHashCache = Caffeine.newBuilder()
                .maximumSize(500_000)
                .expireAfterWrite(Duration.ofHours(1))
                .recordStats()
                .build();

        log.info("Initialized HashCacheService with card cache (100K) and printing cache (500K)");
    }

    /**
     * Gets card hash from cache. Returns null if not cached.
     */
    public String getCardHash(UUID oracleId) {
        return cardHashCache.getIfPresent(oracleId);
    }

    /**
     * Puts card hash into cache.
     */
    public void putCardHash(UUID oracleId, String hash) {
        cardHashCache.put(oracleId, hash);
    }

    /**
     * Gets printing hash from cache. Returns null if not cached.
     */
    public String getPrintingHash(UUID printingId) {
        return printingHashCache.getIfPresent(printingId);
    }

    /**
     * Puts printing hash into cache.
     */
    public void putPrintingHash(UUID printingId, String hash) {
        printingHashCache.put(printingId, hash);
    }

    /**
     * Invalidates a card hash (call when card is updated).
     */
    public void invalidateCardHash(UUID oracleId) {
        cardHashCache.invalidate(oracleId);
    }

    /**
     * Invalidates a printing hash (call when printing is updated).
     */
    public void invalidatePrintingHash(UUID printingId) {
        printingHashCache.invalidate(printingId);
    }

    /**
     * Clears all caches.
     */
    public void clearAll() {
        cardHashCache.invalidateAll();
        printingHashCache.invalidateAll();
        log.info("Cleared all hash caches");
    }

    /**
     * Gets cache statistics for monitoring.
     */
    public String getStats() {
        return String.format("Card cache: %s | Printing cache: %s",
                cardHashCache.stats(),
                printingHashCache.stats());
    }
}
