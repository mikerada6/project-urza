-- =============================================================================
-- Urza-Ingestor Job Tracking Schema
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Job Status Enum
CREATE TYPE job_status AS ENUM ('QUEUED', 'RUNNING', 'COMPLETED', 'FAILED', 'CANCELLED');

-- Job Phase Enum
CREATE TYPE job_phase AS ENUM ('PHASE_1_SETS', 'PHASE_2_CARDS', 'COMPLETE');

-- Ingestion Jobs Table
CREATE TABLE ingestion_jobs (
    id                  BIGSERIAL PRIMARY KEY,
    job_id              UUID NOT NULL UNIQUE DEFAULT uuid_generate_v4(),
    file_path           TEXT,
    file_name           VARCHAR(255),
    file_size_bytes     BIGINT,
    status              job_status NOT NULL DEFAULT 'QUEUED',
    current_phase       job_phase NOT NULL DEFAULT 'PHASE_1_SETS',
    total_sets          INTEGER DEFAULT 0,
    sets_published      INTEGER DEFAULT 0,
    sets_processed      INTEGER DEFAULT 0,
    total_records       INTEGER DEFAULT 0,
    processed_records   INTEGER DEFAULT 0,
    failed_records      INTEGER DEFAULT 0,
    cards_published     INTEGER DEFAULT 0,
    prices_published    INTEGER DEFAULT 0,
    phase1_started_at   TIMESTAMP WITHOUT TIME ZONE,
    phase1_completed_at TIMESTAMP WITHOUT TIME ZONE,
    phase2_started_at   TIMESTAMP WITHOUT TIME ZONE,
    phase2_completed_at TIMESTAMP WITHOUT TIME ZONE,
    started_at          TIMESTAMP WITHOUT TIME ZONE,
    completed_at        TIMESTAMP WITHOUT TIME ZONE,
    error_message       TEXT,
    created_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

CREATE INDEX idx_jobs_status ON ingestion_jobs(status);
CREATE INDEX idx_jobs_created ON ingestion_jobs(created_at DESC);

-- Update trigger
CREATE OR REPLACE FUNCTION update_modified_column() RETURNS TRIGGER AS $$
BEGIN NEW.updated_at = NOW(); RETURN NEW; END; $$ language 'plpgsql';

CREATE TRIGGER tr_jobs_upd BEFORE UPDATE ON ingestion_jobs
FOR EACH ROW EXECUTE PROCEDURE update_modified_column();
