-- =============================================================================
-- V3: Add batch tracking for unified ingestion endpoint
-- =============================================================================
-- This migration adds the ingestion_batches table for tracking groups of
-- related ingestion jobs, and links jobs to their parent batch.
--
-- Key changes:
-- 1. Creates batch_type enum (SINGLE_FILE | BULK_DIRECTORY)
-- 2. Creates ingestion_batches table with aggregate statistics
-- 3. Adds batch_id foreign key to ingestion_jobs (nullable)
-- 4. Adds file_index to ingestion_jobs (determines set publishing)
-- =============================================================================

-- Batch Type Enum
CREATE TYPE batch_type AS ENUM ('SINGLE_FILE', 'BULK_DIRECTORY');

-- Ingestion Batches Table
CREATE TABLE ingestion_batches (
    id                      BIGSERIAL PRIMARY KEY,
    batch_id                UUID NOT NULL UNIQUE DEFAULT uuid_generate_v4(),
    input_path              TEXT NOT NULL,
    batch_type              batch_type NOT NULL,
    prices_only             BOOLEAN NOT NULL DEFAULT false,
    status                  job_status NOT NULL DEFAULT 'QUEUED',

    -- Job tracking
    total_jobs              INTEGER DEFAULT 0,
    completed_jobs          INTEGER DEFAULT 0,
    failed_jobs             INTEGER DEFAULT 0,
    total_files_processed   INTEGER DEFAULT 0,

    -- Aggregate statistics (sum across all child jobs)
    total_cards_published   BIGINT DEFAULT 0,
    total_prices_published  BIGINT DEFAULT 0,
    total_sets_published    INTEGER DEFAULT 0,

    -- Timestamps
    started_at              TIMESTAMP WITHOUT TIME ZONE,
    completed_at            TIMESTAMP WITHOUT TIME ZONE,
    error_message           TEXT,
    created_at              TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at              TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

-- Indexes for batches
CREATE INDEX idx_batches_status ON ingestion_batches(status);
CREATE INDEX idx_batches_created ON ingestion_batches(created_at DESC);
CREATE INDEX idx_batches_type ON ingestion_batches(batch_type);
CREATE INDEX idx_batches_type_status ON ingestion_batches(batch_type, status);

-- Update trigger for batches
CREATE TRIGGER tr_batches_upd BEFORE UPDATE ON ingestion_batches
FOR EACH ROW EXECUTE PROCEDURE update_modified_column();

-- Add batch_id foreign key to ingestion_jobs (nullable for migration)
ALTER TABLE ingestion_jobs
ADD COLUMN batch_id UUID,
ADD COLUMN file_index INTEGER;

-- Index for querying jobs by batch
CREATE INDEX idx_jobs_batch_id ON ingestion_jobs(batch_id);
CREATE INDEX idx_jobs_batch_file_index ON ingestion_jobs(batch_id, file_index);

-- Foreign key constraint (NO CASCADE - preserve jobs if batch deleted)
ALTER TABLE ingestion_jobs
ADD CONSTRAINT fk_jobs_batch
FOREIGN KEY (batch_id) REFERENCES ingestion_batches(batch_id);

-- Comments
COMMENT ON TABLE ingestion_batches IS 'Tracks groups of related ingestion jobs (single file or directory)';
COMMENT ON COLUMN ingestion_batches.batch_id IS 'Unique batch identifier returned to API clients';
COMMENT ON COLUMN ingestion_batches.batch_type IS 'SINGLE_FILE for one file, BULK_DIRECTORY for multiple files';
COMMENT ON COLUMN ingestion_batches.total_jobs IS 'Expected number of child jobs in this batch';
COMMENT ON COLUMN ingestion_batches.total_cards_published IS 'Sum of cards_published across all child jobs';
COMMENT ON COLUMN ingestion_batches.total_prices_published IS 'Sum of prices_published across all child jobs';
COMMENT ON COLUMN ingestion_batches.total_sets_published IS 'Sum of sets_published across all child jobs (only first file)';

COMMENT ON COLUMN ingestion_jobs.batch_id IS 'Parent batch ID (nullable for backward compatibility with existing jobs)';
COMMENT ON COLUMN ingestion_jobs.file_index IS 'Position in batch (1-based). fileIndex=1 publishes sets, fileIndex>1 skips sets';
