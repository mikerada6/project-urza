-- =============================================================================
-- Urza-Market Core Schema - Tall Table Format with Monthly Partitioning
-- =============================================================================
-- Price data stored in tall format (price_type as column)
-- Monthly partitioning on price_history (supports data back to 2022)

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- =============================================================================
-- ENUM TYPES
-- =============================================================================
CREATE TYPE mtg_rarity AS ENUM (
    'COMMON',
    'UNCOMMON',
    'RARE',
    'MYTHIC',
    'SPECIAL',
    'BONUS',
    'UNKNOWN'
);

-- =============================================================================
-- 1. CARD REGISTRY (Denormalized Cache from Catalog)
-- =============================================================================
-- Stores comprehensive card info for quick lookups without calling Catalog service
-- Supports opportunistic registration when price updates arrive before card.registered events
CREATE TABLE card_registry (
    printing_id     UUID NOT NULL PRIMARY KEY,

    -- Nullable fields for opportunistic registration
    -- Will be populated when card.registered event arrives from Catalog
    oracle_id       UUID,
    card_name       VARCHAR(255),
    set_code        VARCHAR(20),
    collector_number VARCHAR(30),

    -- Always populated fields (even for opportunistic registration)
    set_name        VARCHAR(255) NOT NULL,  -- Defaults to "Unknown"
    rarity          mtg_rarity NOT NULL,    -- Defaults to UNKNOWN

    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

CREATE INDEX idx_card_registry_oracle ON card_registry(oracle_id) WHERE oracle_id IS NOT NULL;
CREATE INDEX idx_card_registry_set_cn ON card_registry(set_code, collector_number) WHERE set_code IS NOT NULL AND collector_number IS NOT NULL;

-- =============================================================================
-- 2. PRICE HISTORY (Tall Table with Monthly Partitioning)
-- =============================================================================
-- Time-series price data in tall format
-- Each price type is a separate row (usd, usd_foil, eur, etc.)
-- Monthly partitioning for query performance with historical data
CREATE TABLE price_history (
    id              BIGSERIAL,
    printing_id     UUID NOT NULL,
    price_type      VARCHAR(50) NOT NULL,  -- 'usd', 'usd_foil', 'usd_etched', 'eur', 'eur_foil', 'tix', etc.
    price           NUMERIC(10, 2) NOT NULL,
    price_date      TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),

    -- Composite primary key includes partition key
    PRIMARY KEY (id, price_date),

    -- Foreign key to card registry
    FOREIGN KEY (printing_id) REFERENCES card_registry(printing_id) ON DELETE CASCADE
) PARTITION BY RANGE (price_date);

-- Indexes (inherited by all partitions)
CREATE INDEX idx_price_history_printing_type ON price_history(printing_id, price_type, price_date DESC);
CREATE INDEX idx_price_history_date ON price_history(price_date DESC);
CREATE INDEX idx_price_history_type ON price_history(price_type);

COMMENT ON TABLE price_history IS 'Historical price data with monthly partitioning. Tall table format where each price type is a separate row.';
COMMENT ON COLUMN price_history.price_type IS 'Price format: usd, usd_foil, usd_etched, eur, eur_foil, tix, etc. New types can be added without schema changes.';

-- =============================================================================
-- 3. CREATE PARTITIONS (2022-2026)
-- =============================================================================
-- 2022
CREATE TABLE price_history_2022_01 PARTITION OF price_history FOR VALUES FROM ('2022-01-01') TO ('2022-02-01');
CREATE TABLE price_history_2022_02 PARTITION OF price_history FOR VALUES FROM ('2022-02-01') TO ('2022-03-01');
CREATE TABLE price_history_2022_03 PARTITION OF price_history FOR VALUES FROM ('2022-03-01') TO ('2022-04-01');
CREATE TABLE price_history_2022_04 PARTITION OF price_history FOR VALUES FROM ('2022-04-01') TO ('2022-05-01');
CREATE TABLE price_history_2022_05 PARTITION OF price_history FOR VALUES FROM ('2022-05-01') TO ('2022-06-01');
CREATE TABLE price_history_2022_06 PARTITION OF price_history FOR VALUES FROM ('2022-06-01') TO ('2022-07-01');
CREATE TABLE price_history_2022_07 PARTITION OF price_history FOR VALUES FROM ('2022-07-01') TO ('2022-08-01');
CREATE TABLE price_history_2022_08 PARTITION OF price_history FOR VALUES FROM ('2022-08-01') TO ('2022-09-01');
CREATE TABLE price_history_2022_09 PARTITION OF price_history FOR VALUES FROM ('2022-09-01') TO ('2022-10-01');
CREATE TABLE price_history_2022_10 PARTITION OF price_history FOR VALUES FROM ('2022-10-01') TO ('2022-11-01');
CREATE TABLE price_history_2022_11 PARTITION OF price_history FOR VALUES FROM ('2022-11-01') TO ('2022-12-01');
CREATE TABLE price_history_2022_12 PARTITION OF price_history FOR VALUES FROM ('2022-12-01') TO ('2023-01-01');

-- 2023
CREATE TABLE price_history_2023_01 PARTITION OF price_history FOR VALUES FROM ('2023-01-01') TO ('2023-02-01');
CREATE TABLE price_history_2023_02 PARTITION OF price_history FOR VALUES FROM ('2023-02-01') TO ('2023-03-01');
CREATE TABLE price_history_2023_03 PARTITION OF price_history FOR VALUES FROM ('2023-03-01') TO ('2023-04-01');
CREATE TABLE price_history_2023_04 PARTITION OF price_history FOR VALUES FROM ('2023-04-01') TO ('2023-05-01');
CREATE TABLE price_history_2023_05 PARTITION OF price_history FOR VALUES FROM ('2023-05-01') TO ('2023-06-01');
CREATE TABLE price_history_2023_06 PARTITION OF price_history FOR VALUES FROM ('2023-06-01') TO ('2023-07-01');
CREATE TABLE price_history_2023_07 PARTITION OF price_history FOR VALUES FROM ('2023-07-01') TO ('2023-08-01');
CREATE TABLE price_history_2023_08 PARTITION OF price_history FOR VALUES FROM ('2023-08-01') TO ('2023-09-01');
CREATE TABLE price_history_2023_09 PARTITION OF price_history FOR VALUES FROM ('2023-09-01') TO ('2023-10-01');
CREATE TABLE price_history_2023_10 PARTITION OF price_history FOR VALUES FROM ('2023-10-01') TO ('2023-11-01');
CREATE TABLE price_history_2023_11 PARTITION OF price_history FOR VALUES FROM ('2023-11-01') TO ('2023-12-01');
CREATE TABLE price_history_2023_12 PARTITION OF price_history FOR VALUES FROM ('2023-12-01') TO ('2024-01-01');

-- 2024
CREATE TABLE price_history_2024_01 PARTITION OF price_history FOR VALUES FROM ('2024-01-01') TO ('2024-02-01');
CREATE TABLE price_history_2024_02 PARTITION OF price_history FOR VALUES FROM ('2024-02-01') TO ('2024-03-01');
CREATE TABLE price_history_2024_03 PARTITION OF price_history FOR VALUES FROM ('2024-03-01') TO ('2024-04-01');
CREATE TABLE price_history_2024_04 PARTITION OF price_history FOR VALUES FROM ('2024-04-01') TO ('2024-05-01');
CREATE TABLE price_history_2024_05 PARTITION OF price_history FOR VALUES FROM ('2024-05-01') TO ('2024-06-01');
CREATE TABLE price_history_2024_06 PARTITION OF price_history FOR VALUES FROM ('2024-06-01') TO ('2024-07-01');
CREATE TABLE price_history_2024_07 PARTITION OF price_history FOR VALUES FROM ('2024-07-01') TO ('2024-08-01');
CREATE TABLE price_history_2024_08 PARTITION OF price_history FOR VALUES FROM ('2024-08-01') TO ('2024-09-01');
CREATE TABLE price_history_2024_09 PARTITION OF price_history FOR VALUES FROM ('2024-09-01') TO ('2024-10-01');
CREATE TABLE price_history_2024_10 PARTITION OF price_history FOR VALUES FROM ('2024-10-01') TO ('2024-11-01');
CREATE TABLE price_history_2024_11 PARTITION OF price_history FOR VALUES FROM ('2024-11-01') TO ('2024-12-01');
CREATE TABLE price_history_2024_12 PARTITION OF price_history FOR VALUES FROM ('2024-12-01') TO ('2025-01-01');

-- 2025
CREATE TABLE price_history_2025_01 PARTITION OF price_history FOR VALUES FROM ('2025-01-01') TO ('2025-02-01');
CREATE TABLE price_history_2025_02 PARTITION OF price_history FOR VALUES FROM ('2025-02-01') TO ('2025-03-01');
CREATE TABLE price_history_2025_03 PARTITION OF price_history FOR VALUES FROM ('2025-03-01') TO ('2025-04-01');
CREATE TABLE price_history_2025_04 PARTITION OF price_history FOR VALUES FROM ('2025-04-01') TO ('2025-05-01');
CREATE TABLE price_history_2025_05 PARTITION OF price_history FOR VALUES FROM ('2025-05-01') TO ('2025-06-01');
CREATE TABLE price_history_2025_06 PARTITION OF price_history FOR VALUES FROM ('2025-06-01') TO ('2025-07-01');
CREATE TABLE price_history_2025_07 PARTITION OF price_history FOR VALUES FROM ('2025-07-01') TO ('2025-08-01');
CREATE TABLE price_history_2025_08 PARTITION OF price_history FOR VALUES FROM ('2025-08-01') TO ('2025-09-01');
CREATE TABLE price_history_2025_09 PARTITION OF price_history FOR VALUES FROM ('2025-09-01') TO ('2025-10-01');
CREATE TABLE price_history_2025_10 PARTITION OF price_history FOR VALUES FROM ('2025-10-01') TO ('2025-11-01');
CREATE TABLE price_history_2025_11 PARTITION OF price_history FOR VALUES FROM ('2025-11-01') TO ('2025-12-01');
CREATE TABLE price_history_2025_12 PARTITION OF price_history FOR VALUES FROM ('2025-12-01') TO ('2026-01-01');

-- 2026
CREATE TABLE price_history_2026_01 PARTITION OF price_history FOR VALUES FROM ('2026-01-01') TO ('2026-02-01');
CREATE TABLE price_history_2026_02 PARTITION OF price_history FOR VALUES FROM ('2026-02-01') TO ('2026-03-01');
CREATE TABLE price_history_2026_03 PARTITION OF price_history FOR VALUES FROM ('2026-03-01') TO ('2026-04-01');
CREATE TABLE price_history_2026_04 PARTITION OF price_history FOR VALUES FROM ('2026-04-01') TO ('2026-05-01');
CREATE TABLE price_history_2026_05 PARTITION OF price_history FOR VALUES FROM ('2026-05-01') TO ('2026-06-01');
CREATE TABLE price_history_2026_06 PARTITION OF price_history FOR VALUES FROM ('2026-06-01') TO ('2026-07-01');
CREATE TABLE price_history_2026_07 PARTITION OF price_history FOR VALUES FROM ('2026-07-01') TO ('2026-08-01');
CREATE TABLE price_history_2026_08 PARTITION OF price_history FOR VALUES FROM ('2026-08-01') TO ('2026-09-01');
CREATE TABLE price_history_2026_09 PARTITION OF price_history FOR VALUES FROM ('2026-09-01') TO ('2026-10-01');
CREATE TABLE price_history_2026_10 PARTITION OF price_history FOR VALUES FROM ('2026-10-01') TO ('2026-11-01');
CREATE TABLE price_history_2026_11 PARTITION OF price_history FOR VALUES FROM ('2026-11-01') TO ('2026-12-01');
CREATE TABLE price_history_2026_12 PARTITION OF price_history FOR VALUES FROM ('2026-12-01') TO ('2027-01-01');

-- =============================================================================
-- 4. LATEST PRICES (Tall Table)
-- =============================================================================
-- Materialized view of most recent price for each card/price_type combination
CREATE TABLE latest_prices (
    printing_id     UUID NOT NULL,
    price_type      VARCHAR(50) NOT NULL,
    price           NUMERIC(10, 2) NOT NULL,
    previous_price  NUMERIC(10, 2),  -- For change calculation
    price_change_pct NUMERIC(6, 2),  -- Percentage change from previous
    price_date      TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),

    -- Composite primary key
    PRIMARY KEY (printing_id, price_type),

    -- Foreign key
    FOREIGN KEY (printing_id) REFERENCES card_registry(printing_id) ON DELETE CASCADE
);

CREATE INDEX idx_latest_prices_type ON latest_prices(price_type);
CREATE INDEX idx_latest_prices_date ON latest_prices(price_date DESC);
CREATE INDEX idx_latest_prices_change ON latest_prices(price_change_pct DESC) WHERE price_change_pct IS NOT NULL;

COMMENT ON TABLE latest_prices IS 'Most recent price for each card and price type combination. Updated on each price ingestion.';

-- =============================================================================
-- 5. TRIGGERS
-- =============================================================================
CREATE OR REPLACE FUNCTION update_modified_column() RETURNS TRIGGER AS $$
BEGIN NEW.updated_at = NOW(); RETURN NEW; END; $$ language 'plpgsql';

CREATE TRIGGER tr_card_registry_upd BEFORE UPDATE ON card_registry
    FOR EACH ROW EXECUTE PROCEDURE update_modified_column();

CREATE TRIGGER tr_latest_prices_upd BEFORE UPDATE ON latest_prices
    FOR EACH ROW EXECUTE PROCEDURE update_modified_column();

-- =============================================================================
-- 6. HELPER FUNCTION - Create Future Partitions
-- =============================================================================
-- Usage: SELECT create_monthly_partition('price_history', '2027-01-01');
CREATE OR REPLACE FUNCTION create_monthly_partition(
    parent_table TEXT,
    start_date DATE
) RETURNS VOID AS $$
DECLARE
    partition_name TEXT;
    start_ts TEXT;
    end_ts TEXT;
BEGIN
    partition_name := parent_table || '_' || TO_CHAR(start_date, 'YYYY_MM');
    start_ts := TO_CHAR(start_date, 'YYYY-MM-DD');
    end_ts := TO_CHAR(start_date + INTERVAL '1 month', 'YYYY-MM-DD');

    EXECUTE FORMAT(
        'CREATE TABLE IF NOT EXISTS %I PARTITION OF %I FOR VALUES FROM (%L) TO (%L)',
        partition_name, parent_table, start_ts, end_ts
    );

    RAISE NOTICE 'Created partition: %', partition_name;
END;
$$ LANGUAGE plpgsql;

COMMENT ON FUNCTION create_monthly_partition IS 'Helper function to create new monthly partitions. Call before start of each new month.';
