-- Hash Recalculation Jobs Table
-- Tracks hash recalculation operations for when hash logic changes

CREATE TYPE hash_recalc_target AS ENUM ('CARDS', 'PRINTINGS', 'BOTH');
CREATE TYPE hash_recalc_status AS ENUM ('QUEUED', 'RUNNING', 'COMPLETED', 'FAILED', 'CANCELLED');

CREATE TABLE hash_recalculation_jobs (
    id                      BIGSERIAL PRIMARY KEY,
    job_id                  UUID NOT NULL UNIQUE DEFAULT uuid_generate_v4(),
    target_type             hash_recalc_target NOT NULL,
    status                  hash_recalc_status NOT NULL DEFAULT 'QUEUED',

    -- Progress tracking
    total_records           INTEGER,
    processed_records       INTEGER DEFAULT 0,
    hashes_updated          INTEGER DEFAULT 0,
    hashes_unchanged        INTEGER DEFAULT 0,
    errors_encountered      INTEGER DEFAULT 0,

    -- Error tracking
    error_message           TEXT,

    -- Timing
    started_at              TIMESTAMP,
    completed_at            TIMESTAMP,
    created_at              TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMP NOT NULL DEFAULT NOW()
);

-- Indexes
CREATE INDEX idx_hash_recalc_jobs_job_id ON hash_recalculation_jobs(job_id);
CREATE INDEX idx_hash_recalc_jobs_status ON hash_recalculation_jobs(status);
CREATE INDEX idx_hash_recalc_jobs_created_at ON hash_recalculation_jobs(created_at DESC);

-- Comments
COMMENT ON TABLE hash_recalculation_jobs IS 'Tracks hash recalculation jobs for when hash calculation logic changes';
COMMENT ON COLUMN hash_recalculation_jobs.target_type IS 'What to recalculate: CARDS (oracle data), PRINTINGS (printing data), or BOTH';
COMMENT ON COLUMN hash_recalculation_jobs.status IS 'Current job status';
COMMENT ON COLUMN hash_recalculation_jobs.hashes_updated IS 'Number of hashes that changed and were updated';
COMMENT ON COLUMN hash_recalculation_jobs.hashes_unchanged IS 'Number of hashes that matched existing values';
