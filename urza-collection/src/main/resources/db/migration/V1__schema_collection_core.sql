-- =============================================================================
-- Urza-Collection Core Schema - User Card Collections
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- 1. CARD REGISTRY (Denormalized Cache from Catalog)
-- -----------------------------------------------------------------------------
CREATE TABLE card_registry (
    printing_id     UUID NOT NULL PRIMARY KEY,
    oracle_id       UUID NOT NULL,
    card_name       VARCHAR(255) NOT NULL,
    set_code        VARCHAR(20) NOT NULL,
    collector_number VARCHAR(30) NOT NULL,
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

CREATE INDEX idx_card_registry_oracle ON card_registry(oracle_id);

-- 2. LATEST PRICES (Denormalized Cache from Market)
-- -----------------------------------------------------------------------------
CREATE TABLE latest_prices (
    printing_id     UUID NOT NULL PRIMARY KEY REFERENCES card_registry(printing_id) ON DELETE CASCADE,
    usd_price       NUMERIC(10, 2),
    usd_foil_price  NUMERIC(10, 2),
    updated_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

-- 3. COLLECTION ITEMS (User Owned Cards)
-- -----------------------------------------------------------------------------
CREATE TYPE card_condition AS ENUM ('mint', 'near_mint', 'excellent', 'good', 'light_played', 'played', 'poor', 'unknown');

CREATE TABLE collection_items (
    id              BIGSERIAL PRIMARY KEY,
    user_id         UUID NOT NULL,  -- Foreign key to urza-user service
    printing_id     UUID NOT NULL REFERENCES card_registry(printing_id),

    -- Ownership details
    quantity        INTEGER NOT NULL DEFAULT 1,
    condition       card_condition NOT NULL DEFAULT 'unknown',
    is_foil         BOOLEAN DEFAULT FALSE,
    is_signed       BOOLEAN DEFAULT FALSE,
    is_altered      BOOLEAN DEFAULT FALSE,

    -- Purchase information
    purchase_price  NUMERIC(10, 2),
    purchase_date   DATE,
    purchase_location VARCHAR(255),

    -- Notes
    notes           TEXT,

    -- Tags for organization (e.g., "commander", "modern", "trade-binder")
    tags            TEXT[] NOT NULL DEFAULT '{}',

    -- Timestamps
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

CREATE INDEX idx_collection_user ON collection_items(user_id);
CREATE INDEX idx_collection_card ON collection_items(printing_id);
CREATE INDEX idx_collection_user_card ON collection_items(user_id, printing_id);

-- 4. COLLECTION STATISTICS (Aggregated per user)
-- -----------------------------------------------------------------------------
CREATE TABLE collection_stats (
    user_id             UUID NOT NULL PRIMARY KEY,
    total_cards         INTEGER DEFAULT 0,
    unique_cards        INTEGER DEFAULT 0,
    total_value_usd     NUMERIC(12, 2) DEFAULT 0,
    last_calculated_at  TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

-- 5. AUDIT TRIGGERS
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION update_modified_column() RETURNS TRIGGER AS $$
BEGIN NEW.updated_at = NOW(); RETURN NEW; END; $$ language 'plpgsql';

CREATE TRIGGER tr_card_registry_upd BEFORE UPDATE ON card_registry
    FOR EACH ROW EXECUTE PROCEDURE update_modified_column();
CREATE TRIGGER tr_latest_prices_upd BEFORE UPDATE ON latest_prices
    FOR EACH ROW EXECUTE PROCEDURE update_modified_column();
CREATE TRIGGER tr_collection_items_upd BEFORE UPDATE ON collection_items
    FOR EACH ROW EXECUTE PROCEDURE update_modified_column();
CREATE TRIGGER tr_collection_stats_upd BEFORE UPDATE ON collection_stats
    FOR EACH ROW EXECUTE PROCEDURE update_modified_column();
