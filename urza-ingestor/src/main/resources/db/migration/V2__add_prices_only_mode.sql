-- =============================================================================
-- Add prices_only mode flag to ingestion_jobs
-- =============================================================================
-- Allows testing price ingestion without publishing to sets and catalog

ALTER TABLE ingestion_jobs
ADD COLUMN prices_only BOOLEAN NOT NULL DEFAULT false;

COMMENT ON COLUMN ingestion_jobs.prices_only IS 'If true, only publishes price data (skips Phase 1 sets and Phase 2 card data)';
