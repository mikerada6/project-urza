package com.urza.common.enums.base;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generic lookup service for ScryfallEnum implementations.
 * Provides O(1) cached lookups with Prometheus metrics for hits/misses.
 */
@Slf4j
@Service
public class EnumLookupService {

    private final Map<Class<? extends Enum<?>>, Map<String, Enum<?>>> lookupCache = new ConcurrentHashMap<>();
    private final Set<String> warnedUnknownValues = ConcurrentHashMap.newKeySet();
    private final MeterRegistry meterRegistry;

    public EnumLookupService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    /**
     * Converts a Scryfall API string value to the corresponding enum constant.
     * Uses cached lookup maps for O(1) performance.
     * Returns UNKNOWN constant if the value is not recognized.
     *
     * @param enumClass The enum class to lookup
     * @param scryfall  The Scryfall API string value (case-insensitive)
     * @param <E>       The enum type
     * @return The matching enum constant, or UNKNOWN if not found
     */
    public <E extends Enum<E> & ScryfallEnum> E fromScryfall(Class<E> enumClass, String scryfall) {
        if (scryfall == null || scryfall.isBlank()) {
            incrementCounter(enumClass, "null_input");
            return getUnknownConstant(enumClass);
        }

        Map<String, Enum<?>> cache = lookupCache.computeIfAbsent(enumClass, c -> buildLookupMap(enumClass));

        String normalizedKey = scryfall.trim().toLowerCase();
        E result = enumClass.cast(cache.get(normalizedKey));

        if (result != null) {
            incrementCounter(enumClass, "hit");
        } else {
            incrementCounter(enumClass, "unknown_value");

            // Only warn once per unique enum+value combination
            String warnKey = enumClass.getSimpleName() + ":" + scryfall;
            if (warnedUnknownValues.add(warnKey)) {
                log.warn("Unknown Scryfall value '{}' for enum {}. Returning UNKNOWN constant. Manual intervention may be required to update enum.",
                        scryfall, enumClass.getSimpleName());
            }

            result = getUnknownConstant(enumClass);
        }

        return result;
    }

    /**
     * Retrieves the UNKNOWN constant from an enum class.
     * All ScryfallEnum implementations must have an UNKNOWN constant.
     */
    private <E extends Enum<E>> E getUnknownConstant(Class<E> enumClass) {
        try {
            return Enum.valueOf(enumClass, "UNKNOWN");
        } catch (IllegalArgumentException e) {
            log.error("Enum {} does not have an UNKNOWN constant. This is required for all ScryfallEnum implementations.",
                    enumClass.getSimpleName());
            throw new IllegalStateException("Missing UNKNOWN constant in " + enumClass.getSimpleName(), e);
        }
    }

    /**
     * Builds a lookup map for an enum class.
     * Maps both the enum name() and displayName (for ScryfallEnum) for flexible matching.
     */
    private <E extends Enum<E>> Map<String, Enum<?>> buildLookupMap(Class<E> enumClass) {
        Map<String, Enum<?>> map = new ConcurrentHashMap<>();

        Arrays.stream(enumClass.getEnumConstants()).forEach(constant -> {
            // Index by enum constant name (e.g., "FRAME_2015")
            String name = constant.name();
            map.put(name.toLowerCase(), constant);
            map.put(name, constant);

            // If it's a ScryfallEnum, also index by displayName (e.g., "2015")
            if (constant instanceof ScryfallEnum) {
                ScryfallEnum scryfallEnum = (ScryfallEnum) constant;
                String displayName = scryfallEnum.getDisplayName();
                if (displayName != null && !displayName.isBlank()) {
                    map.put(displayName.toLowerCase(), constant);
                    map.put(displayName, constant);
                }
            }
        });

        log.info("Built lookup cache for {} with {} entries", enumClass.getSimpleName(), map.size());
        return map;
    }

    /**
     * Increments Prometheus counter for enum lookup operations.
     */
    private void incrementCounter(Class<?> enumClass, String result) {
        Counter.builder("urza.enum.lookup")
                .tag("enum", enumClass.getSimpleName())
                .tag("result", result)
                .description("Enum lookup operations by type and result")
                .register(meterRegistry)
                .increment();
    }

    /**
     * Clears the cache for a specific enum (useful for testing or dynamic reloading).
     */
    public void clearCache(Class<? extends Enum<?>> enumClass) {
        lookupCache.remove(enumClass);
        log.info("Cleared lookup cache for {}", enumClass.getSimpleName());
    }

    /**
     * Clears all cached enum lookups.
     */
    public void clearAllCaches() {
        lookupCache.clear();
        log.info("Cleared all enum lookup caches");
    }
}
