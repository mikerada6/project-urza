-- =============================================================================
-- Urza-Catalog Core Schema (Optimized for High-Volume Workflow)
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- 1. ENUM DEFINITIONS
-- -----------------------------------------------------------------------------
CREATE TYPE mtg_layout AS ENUM ('NORMAL', 'SPLIT', 'FLIP', 'TRANSFORM', 'MODAL_DFC', 'MELD', 'LEVELER', 'CLASS', 'SAGA', 'ADVENTURE', 'MUTATE', 'PROTOTYPE', 'BATTLE', 'PLANAR', 'SCHEME', 'VANGUARD', 'TOKEN', 'DOUBLE_FACED_TOKEN', 'EMBLEM', 'AUGMENT', 'HOST', 'ART_SERIES', 'REVERSIBLE_CARD', 'CASE', 'UNKNOWN');
CREATE TYPE mtg_rarity AS ENUM ('COMMON', 'UNCOMMON', 'RARE', 'MYTHIC', 'SPECIAL', 'BONUS', 'UNKNOWN');
CREATE TYPE mtg_security_stamp AS ENUM ('OVAL', 'TRIANGLE', 'ACORN', 'CIRCLE', 'ARENA', 'HEART', 'UNKNOWN');
CREATE TYPE mtg_category AS ENUM ('ART', 'SUPPLEMENTAL', 'INFO', 'BASIC_LAND', 'NON_BASIC_LAND', 'FUNCTIONAL', 'UNKNOWN');
CREATE TYPE mtg_finish AS ENUM ('FOIL', 'NONFOIL', 'ETCHED', 'GLOSSY', 'UNKNOWN');
CREATE TYPE mtg_border_color AS ENUM ('BLACK', 'WHITE', 'BORDERLESS', 'SILVER', 'GOLD', 'YELLOW', 'UNKNOWN');
CREATE TYPE mtg_frame AS ENUM ('FRAME_1993', 'FRAME_1997', 'FRAME_2003', 'FRAME_2015', 'FUTURE', 'UNKNOWN');
CREATE TYPE mtg_frame_effect AS ENUM ('LEGENDARY', 'MIRACLE', 'NYXTOUCHED', 'DRAFT', 'DEVOID', 'TOMBSTONE', 'COLORSHIFTED', 'INVERTED', 'SUNMOONDFC', 'COMPASSLANDDFC', 'ORIGINPWDFC', 'MOONELDRAZIDFC', 'WAXINGANDWANINGMOONDFC', 'SHOWCASE', 'EXTENDEDART', 'COMPANION', 'ETCHED', 'SNOW', 'LESSON', 'SHATTEREDGLASS', 'CONVERGENT', 'GALAXYFOIL', 'SURGEFOIL', 'TEXTURED', 'UNKNOWN');
CREATE TYPE mtg_promo_type AS ENUM ('BOOSTERFUN', 'THICK', 'TEXTURED', 'STEPANDCOMPLEAT', 'REPRINT', 'PRERELEASE', 'JUDGEGIFT', 'BUYABOX', 'BUNDLE', 'DATESTAMPED', 'EVENT', 'INSTORE', 'UNKNOWN');
CREATE TYPE mtg_image_format AS ENUM ('SMALL', 'NORMAL', 'LARGE', 'PNG', 'ART_CROP', 'BORDER_CROP', 'UNKNOWN');
CREATE TYPE img_status AS ENUM ('PENDING', 'DOWNLOADING', 'DOWNLOADED', 'DOWNLOAD_FAILED', 'MISSING', 'PLACEHOLDER', 'LOWRES', 'HIGHRES_SCAN', 'UNKNOWN');
CREATE TYPE mtg_color AS ENUM ('W', 'U', 'B', 'R', 'G');
CREATE TYPE mtg_legality AS ENUM ('LEGAL', 'NOT_LEGAL', 'RESTRICTED', 'BANNED');
CREATE TYPE mtg_game AS ENUM ('PAPER', 'ARENA', 'MTGO', 'ASTRAL', 'SEGA', 'UNKNOWN');
CREATE TYPE mtg_set_type AS ENUM ('CORE', 'EXPANSION', 'MASTERS', 'MASTERPIECE', 'DRAFT_INNOVATION', 'COMMANDER', 'PROCON', 'DUEL_DECK', 'FROM_THE_VAULT', 'PREMIUM_DECK', 'ARCHENEMY', 'PLANECHASE', 'CONSPIRACY', 'VANGUARD', 'FUNNY', 'STARTER', 'BOX', 'PROMO', 'TOKEN', 'MEMORABILIA', 'ALCHEMY', 'ARSENAL', 'SPELLBOOK', 'TREASURE_CHEST', 'MINIGAME', 'ETERNAL', 'UNKNOWN');
CREATE TYPE mtg_language AS ENUM ('EN', 'ES', 'FR', 'DE', 'IT', 'PT', 'JA', 'KO', 'RU', 'ZHS', 'ZHT', 'HE', 'LA', 'GRC', 'AR', 'SA', 'PH', 'QYA', 'UNKNOWN');
CREATE TYPE job_status AS ENUM ('PENDING', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'CANCELLED');

-- 2. MAGIC SETS (Live API Data)
-- -----------------------------------------------------------------------------
CREATE TABLE magic_sets (
    id              UUID NOT NULL PRIMARY KEY,
    code            VARCHAR(20) NOT NULL UNIQUE,
    mtgo_code       VARCHAR(20),
    arena_code      VARCHAR(20),
    tcgplayer_id    INTEGER,
    name            VARCHAR(255) NOT NULL,
    set_type        mtg_set_type NOT NULL DEFAULT 'UNKNOWN',
    released_at     DATE,
    block_code      VARCHAR(20),
    block_name      VARCHAR(255),
    parent_set_code VARCHAR(20),
    card_count      INTEGER DEFAULT 0,
    printed_size    INTEGER,
    is_digital      BOOLEAN DEFAULT FALSE,
    is_foil_only    BOOLEAN DEFAULT FALSE,
    is_nonfoil_only BOOLEAN DEFAULT FALSE,
    scryfall_uri    TEXT,
    api_uri         TEXT,
    icon_svg_uri    TEXT,
    search_uri      TEXT,
    content_hash    VARCHAR(64),
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_sets_ingest_hash ON magic_sets(code, content_hash);

-- 3. CARDS (The Oracle/Abstract Data)
-- -----------------------------------------------------------------------------
CREATE TABLE cards (
    oracle_id       UUID NOT NULL PRIMARY KEY,
    name            VARCHAR(255) NOT NULL,
    layout          mtg_layout NOT NULL,
    category        mtg_category NOT NULL DEFAULT 'UNKNOWN',
    mana_value      DOUBLE PRECISION DEFAULT 0.0,
    color_identity  TEXT[] NOT NULL DEFAULT '{}',
    color_indicator TEXT[] NOT NULL DEFAULT '{}',
    is_reserved     BOOLEAN DEFAULT FALSE,
    color_sort_order INTEGER NOT NULL DEFAULT 12,
    content_hash        VARCHAR(64), -- Deep hash includes child data
    data_timestamp      TIMESTAMP WITHOUT TIME ZONE, -- Timestamp from source file name (prevents stale data overwrites)
    scryfall_updated_at TIMESTAMP WITHOUT TIME ZONE,
    created_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);
-- Optimized for your Cache/Upsert logic
CREATE INDEX idx_cards_ingest_lookup ON cards (oracle_id, content_hash);
CREATE INDEX idx_cards_color_id ON cards USING GIN (color_identity);
CREATE INDEX idx_cards_name_lower ON cards (LOWER(name) text_pattern_ops);
CREATE INDEX idx_cards_color_sort_order ON cards (color_sort_order);

-- 4. CARD FACES (Oracle/Abstract Face Data - same across all printings)
-- -----------------------------------------------------------------------------
CREATE TABLE card_faces (
    id              BIGSERIAL PRIMARY KEY,
    oracle_id       UUID NOT NULL REFERENCES cards(oracle_id) ON DELETE CASCADE,
    face_index      INTEGER NOT NULL,
    name            VARCHAR(255) NOT NULL,
    mana_cost       VARCHAR(100),
    type_line       VARCHAR(255),
    oracle_text     TEXT,
    power           VARCHAR(10),
    toughness       VARCHAR(10),
    loyalty         VARCHAR(10),
    defense         VARCHAR(10),
    colors          TEXT[] NOT NULL DEFAULT '{}',
    keywords        TEXT[] NOT NULL DEFAULT '{}',
    supertypes      TEXT[] NOT NULL DEFAULT '{}',
    types           TEXT[] NOT NULL DEFAULT '{}',
    subtypes        TEXT[] NOT NULL DEFAULT '{}',
    UNIQUE (oracle_id, face_index)
);

-- 5. CARD PRINTINGS (The Physical Representation)
-- -----------------------------------------------------------------------------
CREATE TABLE card_printings (
    id               UUID NOT NULL PRIMARY KEY,
    oracle_id        UUID NOT NULL REFERENCES cards(oracle_id) ON DELETE CASCADE,
    set_code         VARCHAR(20) NOT NULL REFERENCES magic_sets(code),
    collector_number VARCHAR(30) NOT NULL,
    rarity           mtg_rarity NOT NULL,
    flavor_name      VARCHAR(255),
    lang             mtg_language NOT NULL DEFAULT 'EN',
    border_color     mtg_border_color NOT NULL DEFAULT 'UNKNOWN',
    frame            mtg_frame NOT NULL DEFAULT 'UNKNOWN',
    security_stamp   mtg_security_stamp,
    finishes         TEXT[] NOT NULL DEFAULT '{}',
    games            TEXT[] NOT NULL DEFAULT '{}',
    promo_types      TEXT[] NOT NULL DEFAULT '{}',
    frame_effects    TEXT[] NOT NULL DEFAULT '{}',
    attraction_lights INTEGER[] NOT NULL DEFAULT '{}',
    variation_of     UUID,
    is_full_art      BOOLEAN DEFAULT FALSE,
    is_textless      BOOLEAN DEFAULT FALSE,
    is_promo         BOOLEAN DEFAULT FALSE,
    is_reprint       BOOLEAN DEFAULT FALSE,
    is_oversized     BOOLEAN DEFAULT FALSE,
    content_hash        VARCHAR(64),
    data_timestamp      TIMESTAMP WITHOUT TIME ZONE, -- Timestamp from source file name (prevents stale data overwrites)
    scryfall_updated_at TIMESTAMP WITHOUT TIME ZONE,
    created_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_printings_ingest_lookup ON card_printings (id, content_hash);
CREATE INDEX idx_printing_set_lookup ON card_printings (set_code, collector_number);

-- 6. CARD PRINTING FACES (Printing-specific face data - varies by printing)
-- -----------------------------------------------------------------------------
CREATE TABLE card_printing_faces (
    id                  BIGSERIAL PRIMARY KEY,
    card_printing_id    UUID NOT NULL REFERENCES card_printings(id) ON DELETE CASCADE,
    face_index          INTEGER NOT NULL,
    flavor_text         TEXT,
    watermark           VARCHAR(50),
    artist              VARCHAR(255),
    illustration_id     UUID,
    UNIQUE (card_printing_id, face_index)
);

-- 7. LEGALITY
-- -----------------------------------------------------------------------------
CREATE TABLE card_legality (
    oracle_id       UUID NOT NULL REFERENCES cards(oracle_id) ON DELETE CASCADE,
    format          VARCHAR(50) NOT NULL,
    status          mtg_legality NOT NULL,
    PRIMARY KEY (oracle_id, format)
);

-- 8. IMAGES (Lifecycle management)
-- -----------------------------------------------------------------------------
CREATE TABLE card_images (
    id                  BIGSERIAL PRIMARY KEY,
    card_printing_id    UUID NOT NULL REFERENCES card_printings(id) ON DELETE CASCADE,
    face_index          INTEGER NOT NULL DEFAULT 0,
    image_type          mtg_image_format NOT NULL,
    remote_url          TEXT NOT NULL,
    status              img_status DEFAULT 'PENDING',
    local_path          TEXT,
    file_size           BIGINT,
    error_log           TEXT,
    created_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    UNIQUE (card_printing_id, face_index, image_type)
);

-- 9. BULK DOWNLOAD JOBS (Bulk image download tracking)
-- -----------------------------------------------------------------------------
CREATE TABLE bulk_download_jobs (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    status              job_status NOT NULL DEFAULT 'PENDING',
    image_format        VARCHAR(50),
    set_code            VARCHAR(10),
    total_images        INTEGER,
    downloaded_count    INTEGER DEFAULT 0,
    failed_count        INTEGER DEFAULT 0,
    skipped_count       INTEGER DEFAULT 0,
    delay_ms            INTEGER,
    error_message       TEXT,
    created_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    started_at          TIMESTAMP WITHOUT TIME ZONE,
    completed_at        TIMESTAMP WITHOUT TIME ZONE
);

CREATE INDEX idx_bulk_download_jobs_status ON bulk_download_jobs(status);
CREATE INDEX idx_bulk_download_jobs_created_at ON bulk_download_jobs(created_at DESC);

COMMENT ON TABLE bulk_download_jobs IS 'Tracks bulk image download jobs with progress and filtering';
COMMENT ON COLUMN bulk_download_jobs.image_format IS 'Optional filter: specific image format to download';
COMMENT ON COLUMN bulk_download_jobs.set_code IS 'Optional filter: limit downloads to specific set';
COMMENT ON COLUMN bulk_download_jobs.delay_ms IS 'Delay in milliseconds between downloads for rate limiting';

-- 10. GIN INDEXES (For Search)
-- -----------------------------------------------------------------------------
CREATE INDEX idx_faces_types_gin ON card_faces USING GIN (types);
CREATE INDEX idx_faces_subtypes_gin ON card_faces USING GIN (subtypes);
CREATE INDEX idx_faces_keywords_gin ON card_faces USING GIN (keywords);

-- 11. COLOR SORT ORDER FUNCTION
-- -----------------------------------------------------------------------------
-- Function to compute color sort order for WUBRG sorting:
-- 1. White (W)
-- 2. Blue (U)
-- 3. Black (B)
-- 4. Red (R)
-- 5. Green (G)
-- 6. Colorless/Artifacts
-- 7. Multicolor
-- 8. Non-Basic Lands
-- 9. Basic Lands
-- 10. Tokens/Emblems/Supplemental
-- 11. Art/Info Cards
-- 12. Unknown
CREATE OR REPLACE FUNCTION compute_color_sort_order(
    color_identity TEXT[],
    category mtg_category
) RETURNS INTEGER AS $$
BEGIN
    -- Handle non-playable cards first (these go at the end regardless of color)
    IF category = 'UNKNOWN' THEN
        RETURN 12;
    END IF;

    IF category = 'ART' OR category = 'INFO' THEN
        RETURN 11;
    END IF;

    IF category = 'SUPPLEMENTAL' THEN
        RETURN 10;
    END IF;

    -- Non-basic lands (more important/interesting, shown first)
    IF category = 'NON_BASIC_LAND' THEN
        RETURN 8;
    END IF;

    -- Basic lands (shown after non-basic lands)
    IF category = 'BASIC_LAND' THEN
        RETURN 9;
    END IF;

    -- FUNCTIONAL cards - sort by color identity (WUBRG order)
    -- Colorless (empty color identity)
    IF color_identity IS NULL OR array_length(color_identity, 1) IS NULL THEN
        RETURN 6;
    END IF;

    -- Multicolor (2+ colors)
    IF array_length(color_identity, 1) > 1 THEN
        RETURN 7;
    END IF;

    -- Monocolor - check which color (WUBRG order)
    IF 'W' = ANY(color_identity) THEN
        RETURN 1;
    ELSIF 'U' = ANY(color_identity) THEN
        RETURN 2;
    ELSIF 'B' = ANY(color_identity) THEN
        RETURN 3;
    ELSIF 'R' = ANY(color_identity) THEN
        RETURN 4;
    ELSIF 'G' = ANY(color_identity) THEN
        RETURN 5;
    END IF;

    -- Default to colorless
    RETURN 6;
END;
$$ LANGUAGE plpgsql IMMUTABLE;

-- 12. AUDIT TRIGGERS
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION update_modified_column() RETURNS TRIGGER AS $$
BEGIN NEW.updated_at = NOW(); RETURN NEW; END; $$ language 'plpgsql';
CREATE TRIGGER tr_sets_upd BEFORE UPDATE ON magic_sets FOR EACH ROW EXECUTE PROCEDURE update_modified_column();
CREATE TRIGGER tr_cards_upd BEFORE UPDATE ON cards FOR EACH ROW EXECUTE PROCEDURE update_modified_column();
CREATE TRIGGER tr_print_upd BEFORE UPDATE ON card_printings FOR EACH ROW EXECUTE PROCEDURE update_modified_column();
CREATE TRIGGER tr_imgs_upd  BEFORE UPDATE ON card_images FOR EACH ROW EXECUTE PROCEDURE update_modified_column();
