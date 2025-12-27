package com.urza.ingestor.service;

import com.urza.ingestor.repository.IngestionJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Service to track set processing counts in memory and sync to database periodically.
 * This avoids transaction issues with high-frequency database updates.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SetCounterService {

    private final IngestionJobRepository jobRepository;

    // Map of jobId -> atomic counter
    private final Map<UUID, AtomicInteger> counters = new ConcurrentHashMap<>();

    /**
     * Increments the in-memory counter for a job.
     */
    public void incrementCounter(UUID jobId) {
        AtomicInteger counter = counters.computeIfAbsent(jobId, k -> new AtomicInteger(0));
        int newValue = counter.incrementAndGet();
        log.debug("Job {}: Counter incremented to {}", jobId, newValue);
    }

    /**
     * Gets the current count for a job from memory.
     */
    public int getCount(UUID jobId) {
        AtomicInteger counter = counters.get(jobId);
        return counter != null ? counter.get() : 0;
    }

    /**
     * Initializes a counter for a job (call this when job starts).
     */
    public void initializeCounter(UUID jobId, int totalSets) {
        counters.put(jobId, new AtomicInteger(0));
        log.info("Initialized counter for job {} (expecting {} sets)", jobId, totalSets);
    }

    /**
     * Removes counter for a job (call this when job completes).
     */
    public void removeCounter(UUID jobId) {
        counters.remove(jobId);
        log.debug("Removed counter for job {}", jobId);
    }

    /**
     * Periodically syncs all in-memory counters to the database.
     * Runs every 2 seconds.
     */
    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void syncCountersToDatabase() {
        if (counters.isEmpty()) {
            return;
        }

        counters.forEach((jobId, counter) -> {
            try {
                int count = counter.get();
                int updated = jobRepository.updateSetsProcessedCount(jobId, count);
                if (updated > 0) {
                    log.debug("Synced counter to DB: job {} = {}", jobId, count);
                } else {
                    log.warn("Failed to sync counter for job {} - job not found in DB", jobId);
                }
            } catch (Exception e) {
                log.error("Error syncing counter for job {}", jobId, e);
            }
        });
    }
}
