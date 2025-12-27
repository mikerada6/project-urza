package com.urza.ingestor.listener;

import com.urza.common.constants.RabbitConstants;
import com.urza.ingestor.entity.IngestionJob;
import com.urza.ingestor.repository.IngestionJobRepository;
import com.urza.ingestor.service.SetCounterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Listens for set.processed messages from Catalog to track when sets are done processing.
 * Uses in-memory atomic counters to avoid database transaction issues.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SetProcessedListener {

    private final IngestionJobRepository jobRepository;
    private final SetCounterService counterService;
    private final AtomicInteger receivedCount = new AtomicInteger(0);

    /**
     * Handles set.processed event from Catalog.
     * Message payload is just the set code (String).
     * Increments in-memory counter only - database sync happens periodically.
     */
    @RabbitListener(queues = RabbitConstants.QUEUE_SET_PROCESSED_INGESTOR)
    public void handleSetProcessed(String setCode) {
        int received = receivedCount.incrementAndGet();
        log.debug("Received set.processed event #{} for set: {}", received, setCode);

        // Find all running jobs in PHASE_1_SETS
        List<IngestionJob> runningJobs = jobRepository.findByStatusOrderByCreatedAtDesc(com.urza.common.enums.jobs.JobStatus.RUNNING)
                .stream()
                .filter(job -> job.getCurrentPhase() == IngestionJob.JobPhase.PHASE_1_SETS)
                .toList();

        if (runningJobs.isEmpty()) {
            log.warn("Received set.processed for {} but no running jobs in PHASE_1_SETS found! (Total received: {})",
                    setCode, received);
            return;
        }

        // Set MDC for the first running job (typically only one)
        if (!runningJobs.isEmpty()) {
            MDC.put("jobId", runningJobs.get(0).getJobId().toString());
        }

        try {
            // Increment in-memory counter for each running job
            runningJobs.forEach(job -> {
                counterService.incrementCounter(job.getJobId());

                // Log progress every 100 messages
                if (received % 100 == 0) {
                    int currentCount = counterService.getCount(job.getJobId());
                    log.info("Progress: Received {} messages, job {} counter at {}",
                            received, job.getJobId(), currentCount);
                }
            });
        } finally {
            MDC.remove("jobId");
        }
    }
}
