# 2-Phase Ingestion Flow

## Overview

The Ingestor uses a 2-phase approach to ensure sets are in the database before cards are processed.

## Phase 1: Sets

1. **Fetch** - Call `https://api.scryfall.com/sets` to get all sets
2. **Transform** - Convert each set JSON to `SetMessage`
3. **Publish** - Send `SetMessage` to `urza.ingest.exchange` with routing key `set.found`
4. **Wait** - Poll database until `setsProcessed == totalSets`
   - Catalog processes each set and publishes `set.processed` event
   - SetProcessedListener increments `setsProcessed` counter
   - Ingestor polls every 1 second, max wait 5 minutes

## Phase 2: Cards

1. **Stream** - Parse local JSON file card-by-card (memory efficient)
2. **Transform** - Build normalized `CardMessage` with:
   - Core card data (oracle_id, name, layout, mana_value, etc.)
   - Card faces (for multi-face cards)
   - Printing data (scryfall_id, set_code, collector_number, rarity, etc.)
   - Images (all formats for each face)
   - Legalities (all formats)
3. **Publish** - Send two messages per card:
   - `CardMessage` → `card.found` routing key → Catalog
   - `PriceUpdateMessage` → `price.update` routing key → Market & Collection

## Message Flow

```
Ingestor                 RabbitMQ              Catalog
--------                 --------              -------
Phase 1:
  |-- SetMessage ------> set.found ----------> |
  |-- SetMessage ------> set.found ----------> |
  |                                            |
  |                    <---- set.processed ----|
  |                    <---- set.processed ----|
  |                                            |
  [Wait until all sets processed]              |
                                               |
Phase 2:                                       |
  |-- CardMessage -----> card.found ---------> |
  |-- PriceUpdate -----> price.update -------> Market
  |-- CardMessage -----> card.found ---------> |
  |-- PriceUpdate -----> price.update -------> Market
```

## Key Design Decisions

### Why Not Raw JSON?

**Before**: Sent entire Scryfall JSON blob
**Now**: Parse and normalize into structured `CardMessage`

**Benefits**:
- Catalog doesn't parse JSON - just converts strings to enums
- Clear contract between services
- Easier to evolve schema
- Smaller message size (only relevant fields)
- Type validation at boundary

### Why Strings Not Enums in Messages?

**Separation of concerns**:
- Ingestor = Dumb pipe (extracts strings, publishes)
- Catalog/Market/Collection = Smart consumers (use `EnumLookupService` to convert)

**Benefits**:
- Ingestor doesn't fail if Scryfall adds new enum values
- Consumer gets UNKNOWN enum instead of parse error
- Prometheus metrics track unknown values
- Single source of truth for enum conversion

### Why Wait Between Phases?

Sets must exist in `magic_sets` table before cards can reference them via foreign keys.

Without waiting:
- Card references `set_code='mkm'`
- Set 'mkm' doesn't exist yet
- Foreign key violation → card rejected

## Job Tracking

Database columns track both phases:

```sql
current_phase         -- PHASE_1_SETS, PHASE_2_CARDS, COMPLETE
total_sets            -- Sets fetched from API
sets_published        -- Sets sent to RabbitMQ
sets_processed        -- Sets confirmed by Catalog
total_records         -- Cards in JSON file
processed_records     -- Cards streamed
cards_published       -- CardMessages sent
prices_published      -- PriceMessages sent
phase1_started_at     -- When Phase 1 began
phase1_completed_at   -- When all sets published
phase2_started_at     -- When Phase 2 began (after wait)
phase2_completed_at   -- When all cards processed
```

## API Usage

```bash
# Start ingestion
POST /api/ingestion/start
{
  "filePath": "C:/data/scryfall-2022-01-01.json"
}

# Check status
GET /api/ingestion/status/{jobId}
{
  "jobId": "...",
  "status": "RUNNING",
  "currentPhase": "PHASE_2_CARDS",
  "totalSets": 650,
  "setsProcessed": 650,
  "processedRecords": 45000,
  "cardsPublished": 45000,
  "pricesPublished": 45000
}
```

## Error Handling

**Phase 1 Failures**:
- API call fails → Job marked FAILED
- Set publish fails → Job marked FAILED
- Timeout waiting (5 min) → Job marked FAILED

**Phase 2 Failures**:
- File not found → Job marked FAILED
- JSON parse error → Card skipped, `failedRecords++`
- Message publish fails → Retries then fails entire job

## Performance

Typical ingestion (100k cards):

| Phase | Duration | Notes |
|-------|----------|-------|
| Phase 1 | 30-60s | API call + publish ~650 sets |
| Wait | 10-30s | Catalog processing sets |
| Phase 2 | 2-5 min | Stream 100k cards |
| **Total** | **3-7 min** | End to end |

Bottleneck: JSON streaming and message publishing in Phase 2.
