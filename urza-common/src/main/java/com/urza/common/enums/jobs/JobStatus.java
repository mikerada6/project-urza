package com.urza.common.enums.jobs;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum JobStatus implements ScryfallEnum {
    QUEUED("Queued", "Job is queued for execution"),
    RUNNING("Running", "Job is currently executing"),
    COMPLETED("Completed", "Job completed successfully"),
    FAILED("Failed", "Job failed with error"),
    CANCELLED("Cancelled", "Job was cancelled"),
    RETRYING("Retrying", "Job is being retried after failure"),
    UNKNOWN("Unknown", "Unrecognized job status - requires code update");

    private final String displayName;
    private final String description;

    JobStatus(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
