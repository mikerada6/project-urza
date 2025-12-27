# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**Project Urza** is an event-driven microservices ERP system for managing Magic: The Gathering card assets. It processes Scryfall bulk data, tracks market prices, manages user collections, and integrates with robotic vision for card sorting.

**Architecture Pattern**: Event-Driven Microservices with Database-per-Service, using RabbitMQ for async messaging and Spring Cloud Gateway for routing.

## Technology Stack

- **Language**: Java 17
- **Framework**: Spring Boot 3.2.1, Spring Cloud 2023.0.0
- **Database**: PostgreSQL 16 with Flyway migrations
- **Messaging**: RabbitMQ (AMQP)
- **Service Discovery**: Eureka (optional)
- **Config**: Spring Cloud Config (optional)
- **Metrics**: Micrometer + Prometheus
- **Build Tool**: Maven

## Development Commands

### Infrastructure

All infrastructure runs on remote Unraid server at `192.168.86.250`:
- **PostgreSQL**: Port 5432
- **RabbitMQ**: Ports 5672 (AMQP), 15672 (Management UI)
- **Prometheus**: Port 9090
- **Loki**: Port 3100
- **Zipkin**: Port 9411
- **Grafana**: Port 3000

Services are configured to connect to this server (see application.yml files).

### Build & Run

```bash
# Build all modules
mvn clean install

# Build specific module
mvn clean install -pl urza-common,urza-ingestor

# Run a service (example: Ingestor)
mvn spring-boot:run -pl urza-ingestor

# Run with profile
mvn spring-boot:run -pl urza-ingestor -Dspring-boot.run.profiles=local
```

### Database Access

```bash
# Connect to specific database on Unraid server
psql -h 192.168.86.250 -U scrytrack-dev -d scrytrack_ingest
psql -h 192.168.86.250 -U scrytrack-dev -d scrytrack_catalog
psql -h 192.168.86.250 -U scrytrack-dev -d scrytrack_market
```

### RabbitMQ

- **Management UI**: http://192.168.86.250:15672
- **Credentials**: guest/guest
- **AMQP Port**: 5672
- All services configured to connect to Unraid server

### Monitoring & Observability

**Prometheus**: http://192.168.86.250:9090
- All services export metrics via `/actuator/prometheus`
- Micrometer instrumentation with custom metrics
- Query examples in `urza-market/MONITORING.md`
- Prometheus scrapes services from development machine

**Zipkin**: http://192.168.86.250:9411
- Distributed tracing across all services
- Trace IDs in logs: `[traceId,spanId]`
- Batch processing creates parent/child spans
- Services send traces to Unraid server

**Loki**: http://192.168.86.250:3100
- Centralized log aggregation
- All services send logs via loki-logback-appender
- Enhanced labels: app, level, job_id, file, year_month

**Grafana**: http://192.168.86.250:3000
- Dashboards for throughput, latency, errors
- Loki log exploration
- See `urza-market/MONITORING.md` for panel configurations

## Architecture

### Microservices

| Service | Artifact ID | Port | Database | Purpose |
|---------|------------|------|----------|---------|
| **Ingestor** (Mishra) | urza-ingestor | 8084 | scrytrack_ingest | Streams Scryfall bulk JSON files, publishes raw cards/prices/images to RabbitMQ |
| **Catalog** (Oracle) | urza-catalog | 8081 | scrytrack_catalog | Source of truth. Manages cards, sets, printings, images. Handles deduplication |
| **Market** (Tolaria) | urza-market | 8082 | scrytrack_market | Price history tracking. Generates movers & shakers |
| **Collection** (Weatherlight) | urza-collection | 8083 | scrytrack_collection | User inventory, decks, transactions. Robot brain |
| **User** (Planeswalker) | urza-user | 8086 | scrytrack_user | Authentication, registration, JWT issuance |
| **Vision** | urza-vision | 8085 | (Vector Index) | Python service. Perceptual hashing for card identification |
| **Gateway** | urza-gateway | 8080 | - | Edge routing, JWT validation, rate limiting |

### Message Topology

**Topic Exchanges:**

- `urza.ingest.exchange` - Raw card and price broadcasts
- `urza.catalog.exchange` - New card registration events
- `urza.image.exchange` - Image discovery and download
- `urza.vision.exchange` - Image hashing requests
- `urza.user.exchange` - User lifecycle events

**Key Routing Keys:**

- `raw.card.found` - Ingestor → Catalog (full JSON)
- `price.update` - Ingestor → Market, Collection
- `card.registered` - Catalog → Market, Collection (new cards only)
- `image.found` - Ingestor → Catalog
- `image.downloaded` - Catalog → Vision
- `user.deleted` - User → Collection, Market

### Market Database Schema

**Tables:**
- `card_registry` - Denormalized card cache (opportunistic registration for race conditions)
- `price_history` - Time-series price data (**monthly partitioned** for 2022-2026)
- `latest_prices` - Most recent price per card/price_type (optional, see Latest Prices Control)

**Partitioning Strategy:**
- `price_history` partitioned by `price_date` (monthly)
- Pre-created partitions: 2022-01 through 2026-12
- New partitions: Use `create_monthly_partition()` function before each new month
- Query performance: Partition pruning eliminates 95%+ of data for date-range queries

**Tall Table Format:**
- Each price type (usd, usd_foil, eur, etc.) is a **separate row**
- Supports future Scryfall price formats without schema changes
- Index: `(scryfall_id, price_type, price_date DESC)` for fast lookups

### Shared Library (urza-common)

**Location**: `urza-common/src/main/java/com/urza/common/`

**Contains:**
- **Enums** (`enums/`): All Scryfall-compatible enums with UNKNOWN fallback
  - `base/` - ScryfallEnum interface, EnumLookupService with Prometheus metrics
  - `card/` - Rarity, Layout, CardType, etc.
  - `mechanics/` - Color, Legality
  - `printing/` - Finish, BorderColor, Frame, etc.
  - `system/` - Language, SetType, Game
  - `jobs/` - JobStatus, JobType
- **DTOs** (`dto/`): RabbitMQ message schemas (RawCardMessage, PriceUpdateMessage, ImageMessage, etc.)
- **Constants** (`constants/`): RabbitConstants (exchanges, queues, routing keys)
- **Config** (`config/`): UrzaRabbitConfig (auto-creates exchanges)
- **Response** (`response/`): ApiResponse wrapper

### Important Design Patterns

#### 1. Enum Safety with UNKNOWN

All enums implement `ScryfallEnum` and include an `UNKNOWN` constant. When Scryfall introduces new values:

1. `EnumLookupService.fromScryfall()` returns `UNKNOWN` instead of failing
2. Warning logged to application logs
3. Prometheus counter incremented: `urza.enum.lookup{enum="Rarity", result="unknown_value"}`
4. Database stores `UNKNOWN` - queryable for manual intervention
5. Developer updates enum + redeploys

**Never convert enums in Ingestor** - send raw strings. Let consuming services (Catalog/Market/Collection) handle conversion using `EnumLookupService`.

#### 2. Database-per-Service

No cross-database joins. Services communicate via:
- RabbitMQ events (async)
- REST calls through Gateway (sync)
- Local reference caches (e.g., Market caches card names from `card.registered` events)

#### 3. Content Hash Deduplication

Tables use `content_hash` columns:
- Ingestor publishes full JSON
- Catalog calculates hash of incoming data
- Compare with existing hash
- If different: UPDATE + publish `card.registered`
- If same: SKIP (no downstream events)

#### 4. Batch Processing (Market Service)

The Market service processes price updates in **batches of 500** for high-volume ingestion (300k+ messages twice daily):

**Architecture:**
- RabbitMQ batch listener (`batchListenerFactory`) consumes 500 messages at once
- 2-4 concurrent consumers for parallel batch processing
- Single transaction per batch (500x reduction vs individual processing)
- JDBC batch inserts for optimal database throughput

**Performance:**
- **Throughput**: ~2,500 messages/sec (9x improvement over individual processing)
- **Batch latency**: P90 ~800ms, P99 <2s
- **Error isolation**: Invalid messages logged/skipped, don't fail entire batch

**Configuration** (`urza-market/application.yml`):
```yaml
urza.market.batch:
  size: 500              # Messages per batch
  concurrency:
    initial: 2           # Starting consumers
    max: 4               # Max concurrent consumers
```

**Distributed Tracing:**
- Every batch creates a parent span (`price-update-batch`)
- Child spans track: validation, registry lookup, entity building, DB writes, latest prices
- Trace IDs propagated to logs: `[traceId,spanId]`
- View traces in Zipkin: http://localhost:9411

**Key Metrics** (Prometheus):
- `urza_market_messages_processed_total` - Total messages (use `rate()` for msg/sec)
- `urza_market_prices_written_total` - Total price records (use `rate()` for prices/sec)
- `urza_market_batch_processing_time_seconds` - Batch latency histogram
- `urza_market_batch_errors_total` - Failed batches

See `urza-market/MONITORING.md` for detailed metrics and Grafana queries.

#### 5. Latest Prices Control (Market Service)

The `latest_prices` table tracks current prices for movers & shakers calculations. Control via:

**Configuration** (`urza-market/application.yml`):
```yaml
urza.market.update-latest-prices: false  # Disable for backfill, true for live ops
```

**Runtime Control** (no restart needed):
```bash
# Disable during historical backfill (30% performance boost)
curl -X POST http://localhost:8082/api/admin/latest-prices/disable

# Enable for live operations (tracks price changes)
curl -X POST http://localhost:8082/api/admin/latest-prices/enable

# Check status
curl http://localhost:8082/api/admin/latest-prices/status
```

**When to disable:**
- Historical data backfill (2022-2024 archives)
- Avoids overwriting current prices with old data
- Improves throughput: 2,500 msg/sec → 1,800 msg/sec when enabled

See `urza-market/LATEST_PRICES_CONTROL.md` for workflows.

## Ingestion Workflow

### File-Based Ingestion (Current Implementation)

The Ingestor processes local Scryfall bulk JSON files:

1. **Trigger via API**:
   ```bash
   curl -X POST http://localhost:8084/api/ingestion/start \
     -H "Content-Type: application/json" \
     -d '{"filePath": "/path/to/scryfall-cards.json"}'
   ```

2. **Job Tracking**: Creates `ingestion_jobs` record with UUID

3. **Streaming Parse**: Processes JSON without loading entire file into memory

4. **For Each Card**:
   - Publish `RawCardMessage` → Catalog (full JSON for deduplication)
   - If prices exist: Publish `PriceUpdateMessage` → Market, Collection
   - For each image URL: Publish `ImageMessage` → Catalog

5. **Statistics**: Job tracks `processed_records`, `cards_published`, `prices_published`, `images_published`

6. **Monitor**:
   ```bash
   # Check status
   curl http://localhost:8084/api/ingestion/status/{jobId}

   # List recent jobs
   curl http://localhost:8084/api/ingestion/jobs/recent
   ```

### Message Format Example

**PriceUpdateMessage** (all strings for consumer-side enum conversion):
```json
{
  "scryfallId": "550e8400-e29b-41d4-a716-446655440000",
  "oracleId": "...",
  "cardName": "Black Lotus",
  "setCode": "lea",
  "setName": "Limited Edition Alpha",
  "collectorNumber": "232",
  "rarity": "rare",
  "finishes": ["nonfoil"],
  "lang": "en",
  "usdPrice": "50000.00",
  "usdFoilPrice": null
}
```

## Testing

See `TESTING.md` for detailed testing instructions.

**Quick Start**:
```bash
# Ensure Unraid server infrastructure is running (PostgreSQL, RabbitMQ, Zipkin, Loki, Prometheus)

# Build and run
mvn spring-boot:run -pl urza-ingestor

# Trigger ingestion
curl -X POST http://localhost:8084/api/ingestion/start \
  -H "Content-Type: application/json" \
  -d '{"filePath": "C:/data/scryfall-cards-2022.json"}'
```

## Flyway Migrations

Each service has its own migration path:

- `urza-ingestor/src/main/resources/db/migration/` → scrytrack_ingest
- `urza-catalog/src/main/resources/db/migration/` → scrytrack_catalog
- etc.

Naming: `V1__description.sql`, `V2__add_indexes.sql`

Flyway runs automatically on service startup.

## Common Issues

### Enum Conversion
- **Wrong**: Ingestor converts strings to enums before publishing
- **Correct**: Ingestor sends raw strings, consumers use `EnumLookupService`

### RabbitMQ Not Receiving Messages
- Check `UrzaRabbitConfig` is creating exchanges
- Verify routing keys match `RabbitConstants`
- Check RabbitMQ Management UI for exchange bindings

### Database Migration Failures
- Ensure PostgreSQL extensions are enabled: `uuid-ossp`
- Verify enum types match between SQL and Java (use UNKNOWN)
- Check Flyway baseline version if adding migrations to existing DB

### Market Service Slow Throughput (<1000 msg/sec)
1. **Check batch size**: Should be ~500 messages/batch
   ```promql
   rate(urza_market_messages_processed_total[1m]) / rate(urza_market_batch_processed_total[1m])
   ```
2. **Check concurrency**: Logs should show 2-4 `RabbitListenerEndpointContainer` threads
3. **Check if latest_prices is enabled**: Disable for backfill operations
   ```bash
   curl http://localhost:8082/api/admin/latest-prices/status
   ```
4. **Check database performance**: P90 batch DB writes should be <500ms
   ```promql
   histogram_quantile(0.90, rate(urza_market_batch_db_write_seconds_bucket[5m]))
   ```

### Trace IDs Not Appearing in Logs
- Verify `management.tracing.baggage.correlation.enabled: true` in application.yml
- Check logback pattern includes `%X{traceId},%X{spanId}`
- Ensure Spring Boot tracing dependencies are present (micrometer-tracing-bridge-brave)

### Historical Backfill Overwrites Current Prices
- Immediately disable latest_prices: `curl -X POST http://localhost:8082/api/admin/latest-prices/disable`
- Truncate latest_prices table: `TRUNCATE TABLE latest_prices CASCADE;`
- After backfill completes, enable and process ONE current file to repopulate

---

## Quick Reference

### Check Market Service Performance
```bash
# Current throughput (Prometheus)
curl -s 'http://localhost:9090/api/v1/query?query=rate(urza_market_messages_processed_total[1m])'

# Check latest_prices status
curl http://localhost:8082/api/admin/latest-prices/status

# View recent batches in RabbitMQ
# Go to: http://localhost:15672 → Queues → urza.market.price.update
```

### Typical Backfill Workflow
```bash
# 1. Disable latest_prices for performance
curl -X POST http://localhost:8082/api/admin/latest-prices/disable

# 2. Start backfill
curl -X POST http://localhost:8084/api/ingestion/start \
  -H "Content-Type: application/json" \
  -d '{"filePath": "/data/scryfall-2022.json", "pricesOnly": true}'

# 3. Monitor (expect ~2,500 msg/sec)
# Check RabbitMQ dashboard or Prometheus

# 4. After backfill completes, enable for live ops
curl -X POST http://localhost:8082/api/admin/latest-prices/enable

# 5. Process one current file to populate latest_prices
curl -X POST http://localhost:8084/api/ingestion/start \
  -H "Content-Type: application/json" \
  -d '{"filePath": "/data/scryfall-latest.json", "pricesOnly": true}'
```

### Service-Specific Documentation
- **Market Monitoring**: `urza-market/MONITORING.md`
- **Latest Prices Control**: `urza-market/LATEST_PRICES_CONTROL.md`
- **Testing Guide**: `TESTING.md` (if exists)
