# Grafana Dashboards - Project Urza

Complete reference for all Grafana dashboards, panels, and queries for Project Urza observability.

**Focus**: Production `/start` workflow (single-file ingestion) - Ingestor → Catalog → Market

**Data Sources**:
- **Prometheus**: `http://192.168.86.250:9090` - Metrics
- **Loki**: `http://192.168.86.250:3100` - Logs
- **Zipkin**: `http://192.168.86.250:9411` - Traces

---

## Dashboard 1: `/start` Workflow - End-to-End Job Monitoring ⭐

**Purpose**: Monitor production single-file ingestion jobs from Ingestor → Catalog → Market. Track job progress, message processing, queue health, and end-to-end latency.

**Dashboard Variables**:
- `job_id`: Filter by specific ingestion job UUID (manual input or dropdown)
- `time_range`: Last 5m, 15m, 1h, 6h, 24h

### Row 1 - Job Overview

#### Panel: Ingestion Job Status
- **Type**: Stat (multi-stat)
- **Data Source**: Prometheus
- **Queries**:
```promql
# Jobs Started (Full Mode)
sum(urza_ingest_jobs_started_total{mode="full"})

# Jobs Started (Prices Only)
sum(urza_ingest_jobs_started_total{mode="prices_only"})

# Jobs Completed
sum(urza_ingest_jobs_completed_total)

# Jobs Failed
sum(urza_ingest_jobs_failed_total)

# Active Jobs
urza_ingest_jobs_active
```
- **Thresholds**:
  - Active Jobs: Red if > 3 (potential bottleneck)
  - Failed Jobs: Red if > 0

#### Panel: Job Completion Rate
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_ingest_jobs_completed_total[5m]) * 60
```
- **Legend**: Jobs completed per minute
- **Unit**: jobs/min

#### Panel: Job Duration (P50/P90/P99)
- **Type**: Graph
- **Data Source**: Prometheus
- **Queries**:
```promql
# P50 (Median)
histogram_quantile(0.50, rate(urza_ingest_job_duration_seconds_bucket[5m]))

# P90
histogram_quantile(0.90, rate(urza_ingest_job_duration_seconds_bucket[5m]))

# P99
histogram_quantile(0.99, rate(urza_ingest_job_duration_seconds_bucket[5m]))
```
- **Legend**: `P{{quantile}}`
- **Unit**: Minutes
- **Alert**: P90 > 30 minutes

---

### Row 2 - Catalog Message Processing (Cards)

#### Panel: Card Messages Received/Processed
- **Type**: Graph
- **Data Source**: Prometheus
- **Queries**:
```promql
# Received (messages/sec)
rate(urza_catalog_messages_received_total{type="card"}[1m])

# Processed (new or updated)
rate(urza_catalog_messages_processed_total{type="card",result="new_or_updated"}[1m])

# Skipped (hash match, no changes)
rate(urza_catalog_messages_processed_total{type="card",result="skipped"}[1m])
```
- **Legend**: `{{result}}`
- **Target**: ~1,500-3,000 cards/sec (depends on hardware)

#### Panel: Card Processing Latency (P50/P90/P99)
- **Type**: Graph
- **Data Source**: Prometheus
- **Queries**:
```promql
# P50
histogram_quantile(0.50, rate(urza_catalog_message_processing_time_seconds_bucket{type="card"}[5m]))

# P90
histogram_quantile(0.90, rate(urza_catalog_message_processing_time_seconds_bucket{type="card"}[5m]))

# P99
histogram_quantile(0.99, rate(urza_catalog_message_processing_time_seconds_bucket{type="card"}[5m]))
```
- **Unit**: Milliseconds
- **Alert**: P90 > 500ms

#### Panel: Card Skip Rate (%)
- **Type**: Stat
- **Data Source**: Prometheus
- **Query**:
```promql
100 * (
  rate(urza_catalog_messages_processed_total{type="card",result="skipped"}[5m]) /
  (rate(urza_catalog_messages_processed_total{type="card",result="new_or_updated"}[5m]) +
   rate(urza_catalog_messages_processed_total{type="card",result="skipped"}[5m]))
)
```
- **Description**: Percentage of cards skipped (hash match, no update)
- **Expected**: 80-95% for re-ingestion of same file

#### Panel: Card Message Age (Time in Queue)
- **Type**: Graph
- **Data Source**: Prometheus
- **Queries**:
```promql
# P90 message age
histogram_quantile(0.90, rate(urza_catalog_message_age_seconds_bucket{type="card"}[5m]))

# P99 message age
histogram_quantile(0.99, rate(urza_catalog_message_age_seconds_bucket{type="card"}[5m]))
```
- **Unit**: Seconds
- **Alert**: P90 > 10 seconds (Catalog falling behind)

---

### Row 3 - Catalog Message Processing (Sets)

#### Panel: Set Messages Received/Processed
- **Type**: Graph
- **Data Source**: Prometheus
- **Queries**:
```promql
# Received
rate(urza_catalog_messages_received_total{type="set"}[1m])

# Processed
rate(urza_catalog_messages_processed_total{type="set"}[1m])
```
- **Expected**: ~850 sets total (processing completes in <30 seconds)

#### Panel: Set Processing Latency (P90)
- **Type**: Stat
- **Data Source**: Prometheus
- **Query**:
```promql
histogram_quantile(0.90, rate(urza_catalog_message_processing_time_seconds_bucket{type="set"}[5m])) * 1000
```
- **Unit**: Milliseconds
- **Target**: < 50ms

---

### Row 4 - Queue Health & Backpressure

#### Panel: Catalog Queue Depths
- **Type**: Gauge (multi-gauge)
- **Data Source**: Prometheus
- **Queries**:
```promql
# Card Queue
urza_catalog_queue_depth{queue="card"}

# Set Queue
urza_catalog_queue_depth{queue="set"}
```
- **Thresholds**:
  - Card Queue: Green < 10k, Yellow 10k-50k, Red > 50k
  - Set Queue: Green < 500, Yellow 500-1k, Red > 1k

#### Panel: Queue Depth Over Time
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
urza_catalog_queue_depth
```
- **Legend**: `{{queue}}`
- **Description**: Monitor if Catalog is keeping up or falling behind

#### Panel: Queue Growth Rate
- **Type**: Stat
- **Data Source**: Prometheus
- **Query**:
```promql
deriv(urza_catalog_queue_depth{queue="card"}[5m])
```
- **Description**: Messages/sec queue is growing (negative = draining, positive = growing)
- **Alert**: Positive for > 10 minutes

---

### Row 5 - Error Tracking

#### Panel: Catalog Error Rate
- **Type**: Graph
- **Data Source**: Prometheus
- **Queries**:
```promql
# Card errors/sec
rate(urza_catalog_messages_errors_total{type="card"}[5m])

# Set errors/sec
rate(urza_catalog_messages_errors_total{type="set"}[5m])
```
- **Alert**: Any non-zero value

#### Panel: Card Error Percentage
- **Type**: Stat
- **Data Source**: Prometheus
- **Query**:
```promql
100 * (
  rate(urza_catalog_messages_errors_total{type="card"}[5m]) /
  rate(urza_catalog_messages_received_total{type="card"}[5m])
)
```
- **Target**: < 0.1%

---

### Row 6 - Job Logs (Filtered by job_id)

#### Panel: Job Progress Logs
- **Type**: Logs
- **Data Source**: Loki
- **Query** (using dashboard variable `$job_id`):
```logql
{app=~"urza-(ingestor|catalog)", job_id="$job_id"}
  |~ "Phase|Processed|completed|Published"
```
- **Description**: See all logs for a specific ingestion job across Ingestor and Catalog

#### Panel: Error Logs for Job
- **Type**: Logs
- **Data Source**: Loki
- **Query**:
```logql
{app=~"urza-(ingestor|catalog)", job_id="$job_id", level="ERROR"}
```

#### Panel: Specific Card Tracking
- **Type**: Logs
- **Data Source**: Loki
- **Query** (using variable `$oracle_id` or `$printing_id`):
```logql
# Track by oracle_id
{app="urza-catalog", oracle_id="$oracle_id"}

# Track by printing_id
{app="urza-catalog", printing_id="$printing_id"}

# Track by set_code
{app="urza-catalog", set_code="$set_code"}
```

---

### Row 7 - Distributed Tracing

#### Panel: Trace ID Lookup
- **Type**: Logs
- **Data Source**: Loki
- **Query**:
```logql
{app=~"urza-.*"} |~ "traceId=$trace_id"
```
- **Description**: Find all logs for a specific distributed trace
- **Link**: Add drilldown link to Zipkin UI: `http://192.168.86.250:9411/zipkin/traces/$trace_id`

---

## Dashboard 2: Catalog Service - Detailed Message Processing

**Purpose**: Deep dive into Catalog message processing stages, cache performance, and database operations.

### Row 1 - Throughput Overview

#### Panel: Total Messages Processed
- **Type**: Stat (multi-stat)
- **Data Source**: Prometheus
- **Queries**:
```promql
# Total cards processed
sum(urza_catalog_messages_processed_total{type="card"})

# Total sets processed
sum(urza_catalog_messages_processed_total{type="set"})
```

#### Panel: Processing Rate by Type
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_catalog_messages_processed_total[1m])
```
- **Legend**: `{{type}} - {{result}}`

---

### Row 2 - Processing Stage Breakdown

**Note**: These metrics require additional instrumentation in CardProcessorService (Priority 4 from original plan - not yet implemented)

#### Panel: Card Core Processing Time
- **Type**: Graph
- **Data Source**: Prometheus
- **Query** (FUTURE):
```promql
rate(urza_catalog_card_core_processing_time_seconds_sum[5m]) /
rate(urza_catalog_card_core_processing_time_seconds_count[5m])
```
- **Description**: Time to process card core data (oracle data)

#### Panel: Printing Processing Time
- **Type**: Graph
- **Data Source**: Prometheus
- **Query** (FUTURE):
```promql
rate(urza_catalog_printing_processing_time_seconds_sum[5m]) /
rate(urza_catalog_printing_processing_time_seconds_count[5m])
```
- **Description**: Time to process card printing data

#### Panel: Database Write Time
- **Type**: Graph
- **Data Source**: Prometheus
- **Query** (FUTURE):
```promql
rate(urza_catalog_db_write_time_seconds_sum[5m]) /
rate(urza_catalog_db_write_time_seconds_count[5m])
```
- **Alert**: P90 > 100ms indicates DB bottleneck

---

### Row 3 - Cache Performance

**Note**: Requires cache metrics in CardProcessorService (not yet implemented)

#### Panel: Cache Hit Rate (%)
- **Type**: Stat
- **Data Source**: Prometheus
- **Query** (FUTURE):
```promql
100 * (
  rate(urza_catalog_cache_hits_total[5m]) /
  (rate(urza_catalog_cache_hits_total[5m]) + rate(urza_catalog_cache_misses_total[5m]))
)
```
- **Target**: > 80% for re-ingestion

---

### Row 4 - Catalog Logs

#### Panel: Card Processing Logs
- **Type**: Logs
- **Data Source**: Loki
- **Query**:
```logql
{app="urza-catalog", type="card"}
  |~ "Processed|cards|new or updated"
```

#### Panel: Set Processing Logs
- **Type**: Logs
- **Data Source**: Loki
- **Query**:
```logql
{app="urza-catalog", type="set"}
  |~ "set.found|Saved set"
```

---

## Dashboard 3: Market Service - Price Processing

**Purpose**: Monitor Market service batch processing and price ingestion.

### Row 1 - Throughput

#### Panel: Messages Processed Per Second
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_market_messages_processed_total[1m])
```
- **Target**: ~2,500 msg/sec during bulk ingestion

#### Panel: Prices Written Per Second
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_market_prices_written_total[1m])
```
- **Description**: Each message can have multiple price types (usd, eur, etc.)

#### Panel: Total Messages Processed
- **Type**: Stat
- **Data Source**: Prometheus
- **Query**:
```promql
sum(urza_market_messages_processed_total)
```

---

### Row 2 - Batch Performance

#### Panel: Batch Processing Time (Avg)
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_market_batch_processing_time_seconds_sum[5m]) /
rate(urza_market_batch_processing_time_seconds_count[5m])
```
- **Target**: < 1 second for 500-message batches

#### Panel: Batch Processing Time (P90)
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
histogram_quantile(0.90,
  rate(urza_market_batch_processing_time_seconds_bucket[5m]))
```
- **Alert**: P90 > 2 seconds

#### Panel: Batches Processed
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_market_batch_processed_total[5m])
```

#### Panel: Messages Per Batch
- **Type**: Stat
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_market_messages_processed_total[1m]) /
rate(urza_market_batch_processed_total[1m])
```
- **Expected**: ~500

#### Panel: End-to-End Latency (Ingestor → Market)
- **Type**: Graph
- **Data Source**: Prometheus
- **Queries**:
```promql
# P50
histogram_quantile(0.50, rate(urza_market_message_e2e_latency_seconds_bucket[5m]))

# P90
histogram_quantile(0.90, rate(urza_market_message_e2e_latency_seconds_bucket[5m]))

# P99
histogram_quantile(0.99, rate(urza_market_message_e2e_latency_seconds_bucket[5m]))
```
- **Description**: Time from message publish (Ingestor) to database write (Market)
- **Alert**: P90 > 10 seconds

---

### Row 3 - Database Performance

#### Panel: Registry Lookup Time
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_market_batch_registry_lookup_seconds_sum[5m]) /
rate(urza_market_batch_registry_lookup_seconds_count[5m])
```

#### Panel: Database Write Time
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_market_batch_db_write_seconds_sum[5m]) /
rate(urza_market_batch_db_write_seconds_count[5m])
```
- **Alert**: P90 > 500ms indicates DB bottleneck

#### Panel: HikariCP Connection Pool (Market)
- **Type**: Graph
- **Data Source**: Prometheus
- **Queries**:
```promql
# Active connections
hikari_connections_active{pool="scrytrack_market"}

# Idle connections
hikari_connections_idle{pool="scrytrack_market"}

# Pending threads
hikari_connections_pending_threads{pool="scrytrack_market"}
```
- **Alert**: Idle connections < 1

---

### Row 4 - Errors

#### Panel: Batch Errors
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_market_batch_errors_total[5m])
```
- **Alert**: Any non-zero value

#### Panel: Individual Message Errors
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_market_batch_message_errors_total[5m])
```

#### Panel: Error Rate (%)
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
100 * (
  rate(urza_market_batch_message_errors_total[5m]) /
  rate(urza_market_messages_processed_total[5m])
)
```

---

### Row 5 - Logs

#### Panel: Batch Processing Logs
- **Type**: Logs
- **Data Source**: Loki
- **Query**:
```logql
{app="urza-market"}
  |~ "Received batch|Batch had.*invalid"
```

#### Panel: Batch Logs by ID
- **Type**: Logs
- **Data Source**: Loki
- **Query** (using variable `$batch_id`):
```logql
{app="urza-market", batch_id="$batch_id"}
```

---

## Dashboard 4: HikariCP & Database Health

**Purpose**: Monitor database connection pools across all services.

### Row 1 - Connection Pool Overview

#### Panel: Active Connections (All Services)
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
hikari_connections_active{pool=~"scrytrack.*"}
```
- **Legend**: `{{pool}}`

#### Panel: Idle Connections (All Services)
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
hikari_connections_idle{pool=~"scrytrack.*"}
```

#### Panel: Connection Timeouts
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(hikari_connections_timeout_total{pool=~"scrytrack.*"}[5m])
```
- **Alert**: Any non-zero value

---

### Row 2 - Service-Specific Pools

#### Panel: Ingestor Connection Pool
- **Type**: Stat (multi-stat)
- **Data Source**: Prometheus
- **Queries**:
```promql
hikari_connections_active{pool="scrytrack_ingest"}
hikari_connections_idle{pool="scrytrack_ingest"}
hikari_connections_max{pool="scrytrack_ingest"}
```

#### Panel: Catalog Connection Pool
- **Type**: Stat (multi-stat)
- **Data Source**: Prometheus
- **Queries**:
```promql
hikari_connections_active{pool="scrytrack_catalog"}
hikari_connections_idle{pool="scrytrack_catalog"}
hikari_connections_max{pool="scrytrack_catalog"}
```

#### Panel: Market Connection Pool
- **Type**: Stat (multi-stat)
- **Data Source**: Prometheus
- **Queries**:
```promql
hikari_connections_active{pool="scrytrack_market"}
hikari_connections_idle{pool="scrytrack_market"}
hikari_connections_max{pool="scrytrack_market"}
```

---

## Dashboard 5: Bulk Directory Processing (Historical Backfill)

**Purpose**: Monitor bulk-directory processing operations for historical data backfills.

### Row 1 - Overview

#### Panel: Bulk Processing Status
- **Type**: Stat
- **Data Source**: Prometheus
- **Query**:
```promql
# Files processed (success)
sum(urza_bulk_files_processed_total{status="success"})
```
- **Additional Stats**:
  - Failed: `sum(urza_bulk_files_processed_total{status="failed"})`
  - Total: `sum(urza_bulk_files_processed_total)`

#### Panel: Last File Processed (Heartbeat)
- **Type**: Stat
- **Data Source**: Prometheus
- **Query**:
```promql
urza_bulk_last_file_processed_timestamp_seconds
```
- **Unit**: Seconds ago
- **Alert**: > 3600 (1 hour - indicates stall)

#### Panel: Current Queue Depth
- **Type**: Gauge
- **Data Source**: Prometheus
- **Query**:
```promql
urza_bulk_queue_depth{queue="urza.market.price.update"}
```
- **Thresholds**:
  - Green: < 10,000
  - Yellow: 10,000 - 30,000
  - Red: > 30,000

---

### Row 2 - Throughput

#### Panel: Files Processed Per Hour
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_bulk_files_processed_total{status="success"}[1h]) * 3600
```

#### Panel: Average File Processing Time
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(urza_bulk_file_processing_time_seconds_sum[5m]) /
rate(urza_bulk_file_processing_time_seconds_count[5m])
```
- **Unit**: Minutes

---

### Row 3 - Logs

#### Panel: Bulk Processing Logs
- **Type**: Logs
- **Data Source**: Loki
- **Query**:
```logql
{app="urza-ingestor"}
  |~ "FILE START|FILE COMPLETE|Bulk processing"
```

#### Panel: Specific File Logs (variable)
- **Type**: Logs
- **Data Source**: Loki
- **Query** (using dashboard variable `$filename`):
```logql
{app="urza-ingestor", file="$filename"}
```

---

## Dashboard 6: System Overview

**Purpose**: High-level view of all services health and performance.

### Row 1 - Service Health

#### Panel: Service Status
- **Type**: Stat (multi-stat)
- **Data Source**: Prometheus
- **Query** (for each service):
```promql
up{job="urza-ingestor"}
up{job="urza-catalog"}
up{job="urza-market"}
up{job="urza-collection"}
up{job="urza-gateway"}
```
- **Thresholds**:
  - Red: 0 (down)
  - Green: 1 (up)

---

### Row 2 - JVM Metrics

#### Panel: JVM Heap Usage
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
jvm_memory_used_bytes{area="heap"} / jvm_memory_max_bytes{area="heap"} * 100
```
- **Legend**: `{{application}}`
- **Alert**: > 85%

#### Panel: GC Pause Time
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(jvm_gc_pause_seconds_sum[5m])
```

---

### Row 3 - HTTP Metrics

#### Panel: Request Rate
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
rate(http_server_requests_seconds_count[5m])
```
- **Legend**: `{{application}} - {{uri}}`

#### Panel: Request Duration (P95)
- **Type**: Graph
- **Data Source**: Prometheus
- **Query**:
```promql
histogram_quantile(0.95,
  rate(http_server_requests_seconds_bucket[5m]))
```

---

## Dashboard Variables (Reusable)

Define these variables at the dashboard level for filtering:

### Job ID Filter
- **Name**: `job_id`
- **Type**: Text box or Query
- **Query** (if using Loki):
```logql
label_values({app="urza-ingestor"}, job_id)
```
- **Description**: Filter logs and metrics by specific ingestion job

### Oracle ID / Printing ID / Set Code
- **Name**: `oracle_id`, `printing_id`, `set_code`
- **Type**: Text box
- **Description**: Track specific cards through the system

### Batch ID (Market Service)
- **Name**: `batch_id`
- **Type**: Text box
- **Description**: Filter Market service logs by batch

### Service Filter
- **Name**: `service`
- **Type**: Query
- **Data Source**: Prometheus
- **Query**: `label_values(up, job)`
- **Multi-select**: Yes

### Time Range Presets
- Last 5 minutes
- Last 15 minutes
- Last 1 hour
- Last 6 hours
- Last 24 hours
- Last 7 days

---

## Alert Rules

### Prometheus Alerting Rules

Create these in Prometheus `alert.rules.yml`:

**Context**: The `/start` workflow runs 1-2 times per day, and bulk processing is rare (backfill/recovery only). Most of the time, the system is idle. Alerts focus on **failures during active processing** rather than inactivity.

**Strategy**:
- Use `urza_ingest_jobs_active > 0` to condition alerts on active jobs
- Focus on error rates, resource exhaustion, and service health
- Avoid "processing stalled" alerts that fire during normal idle periods
- Use longer `for` durations to avoid alerting during normal job completion

```yaml
groups:
  - name: urza_workflow_failures
    interval: 30s
    rules:
      # Job Failures - Alert on any job that fails
      - alert: IngestionJobFailed
        expr: increase(urza_ingest_jobs_failed_total[5m]) > 0
        for: 1m
        labels:
          severity: critical
        annotations:
          summary: "Ingestion job failed"
          description: "{{ $value }} ingestion job(s) failed in the last 5 minutes"

      # Processing Errors - Alert on catalog processing errors
      - alert: CatalogCardProcessingErrors
        expr: rate(urza_catalog_messages_errors_total{type="card"}[5m]) > 0
        for: 2m
        labels:
          severity: critical
        annotations:
          summary: "Catalog is encountering card processing errors"
          description: "Error rate: {{ $value }} errors/sec"

      # Processing Errors - Alert on catalog set processing errors
      - alert: CatalogSetProcessingErrors
        expr: rate(urza_catalog_messages_errors_total{type="set"}[5m]) > 0
        for: 2m
        labels:
          severity: warning
        annotations:
          summary: "Catalog is encountering set processing errors"
          description: "Error rate: {{ $value }} errors/sec"

      # Market Batch Errors
      - alert: MarketBatchProcessingErrors
        expr: rate(urza_market_batch_errors_total[5m]) > 0
        for: 2m
        labels:
          severity: critical
        annotations:
          summary: "Market service is encountering batch processing errors"
          description: "Error rate: {{ $value }} batch errors/sec"

  - name: urza_workflow_performance
    interval: 30s
    rules:
      # Queue Backed Up - Only alert if queue is growing AND job is active
      - alert: CatalogCardQueueBackedUp
        expr: |
          urza_catalog_queue_depth{queue="card"} > 50000
          and urza_ingest_jobs_active > 0
        for: 10m
        labels:
          severity: warning
        annotations:
          summary: "Catalog card queue is backed up during active processing"
          description: "Queue depth: {{ $value }} messages (threshold: 50k). Catalog may be falling behind."

      # Queue Growing - Detect if queue is continuously growing
      - alert: CatalogQueueGrowingContinuously
        expr: |
          deriv(urza_catalog_queue_depth{queue="card"}[5m]) > 100
          and urza_catalog_queue_depth{queue="card"} > 10000
        for: 10m
        labels:
          severity: warning
        annotations:
          summary: "Catalog queue is continuously growing"
          description: "Queue growing at {{ $value }} msg/sec. Current depth: {{ $value }}"

      # Processing Stalled DURING Active Job
      - alert: CatalogProcessingStalled
        expr: |
          urza_catalog_queue_depth{queue="card"} > 1000
          and rate(urza_catalog_messages_processed_total{type="card"}[5m]) == 0
          and urza_ingest_jobs_active > 0
        for: 5m
        labels:
          severity: critical
        annotations:
          summary: "Catalog has stopped processing cards despite active job and queued messages"
          description: "Queue has {{ $value }} messages but no processing in 5 minutes"

      # High Processing Latency - Only during active processing
      - alert: CatalogHighLatency
        expr: |
          histogram_quantile(0.90,
            rate(urza_catalog_message_processing_time_seconds_bucket{type="card"}[5m])) > 0.5
          and rate(urza_catalog_messages_processed_total{type="card"}[5m]) > 0
        for: 10m
        labels:
          severity: warning
        annotations:
          summary: "Catalog card processing is slow"
          description: "P90 processing time is {{ $value }}s (threshold: 0.5s)"

      # Messages Aging in Queue - Only if job is active
      - alert: CatalogMessagesAging
        expr: |
          histogram_quantile(0.90,
            rate(urza_catalog_message_age_seconds_bucket{type="card"}[5m])) > 30
          and urza_ingest_jobs_active > 0
        for: 10m
        labels:
          severity: warning
        annotations:
          summary: "Messages waiting in catalog queue too long"
          description: "P90 message age is {{ $value }}s (threshold: 30s). Catalog may be falling behind."

      # Market Batch Processing Slow - Only during active processing
      - alert: MarketBatchProcessingSlow
        expr: |
          histogram_quantile(0.90,
            rate(urza_market_batch_processing_time_seconds_bucket[5m])) > 3
          and rate(urza_market_messages_processed_total[5m]) > 0
        for: 10m
        labels:
          severity: warning
        annotations:
          summary: "Market service batch processing is slow"
          description: "P90 batch processing time is {{ $value }}s (threshold: 3s)"

      # High End-to-End Latency - Only during active processing
      - alert: HighE2ELatency
        expr: |
          histogram_quantile(0.90,
            rate(urza_market_message_e2e_latency_seconds_bucket[5m])) > 30
          and rate(urza_market_messages_processed_total[5m]) > 0
        for: 10m
        labels:
          severity: warning
        annotations:
          summary: "High end-to-end latency (Ingestor → Market)"
          description: "P90 latency is {{ $value }}s (threshold: 30s)"

  - name: urza_infrastructure
    interval: 30s
    rules:
      # Database Connection Pool Exhausted
      - alert: DatabaseConnectionPoolExhausted
        expr: hikari_connections_idle{pool=~"scrytrack.*"} < 1
        for: 2m
        labels:
          severity: critical
        annotations:
          summary: "Database connection pool exhausted on {{ $labels.pool }}"
          description: "No idle connections available. Active: {{ $value }}"

      # Connection Pool Near Exhaustion
      - alert: DatabaseConnectionPoolLow
        expr: |
          hikari_connections_idle{pool=~"scrytrack.*"} < 3
          and hikari_connections_active{pool=~"scrytrack.*"} > 5
        for: 5m
        labels:
          severity: warning
        annotations:
          summary: "Database connection pool running low on {{ $labels.pool }}"
          description: "Only {{ $value }} idle connections remaining"

      # Service Down
      - alert: ServiceDown
        expr: up{job=~"urza-.*"} == 0
        for: 2m
        labels:
          severity: critical
        annotations:
          summary: "Service {{ $labels.job }} is down"
          description: "Service has been unreachable for more than 2 minutes"

      # JVM Memory High
      - alert: HighHeapUsage
        expr: |
          (jvm_memory_used_bytes{area="heap"} /
           jvm_memory_max_bytes{area="heap"}) * 100 > 85
        for: 10m
        labels:
          severity: warning
        annotations:
          summary: "High JVM heap usage on {{ $labels.application }}"
          description: "Heap usage: {{ $value }}% (threshold: 85%)"

      # JVM Memory Critical
      - alert: CriticalHeapUsage
        expr: |
          (jvm_memory_used_bytes{area="heap"} /
           jvm_memory_max_bytes{area="heap"}) * 100 > 95
        for: 5m
        labels:
          severity: critical
        annotations:
          summary: "Critical JVM heap usage on {{ $labels.application }}"
          description: "Heap usage: {{ $value }}% (threshold: 95%). OOM risk!"

  - name: urza_bulk_processing
    interval: 30s
    rules:
      # Bulk Processing - Only if bulk metrics exist (bulk job running)
      - alert: BulkProcessingStalled
        expr: |
          urza_bulk_last_file_processed_timestamp_seconds > 7200
          and rate(urza_bulk_files_processed_total[10m]) > 0
        for: 10m
        labels:
          severity: warning
        annotations:
          summary: "Bulk directory processing may be stalled"
          description: "No files processed in {{ $value }} seconds, but bulk job appears to be running"

      # Bulk Processing - High failure rate
      - alert: BulkProcessingHighFailures
        expr: |
          rate(urza_bulk_files_processed_total{status="failed"}[10m]) /
          rate(urza_bulk_files_processed_total[10m]) > 0.1
        for: 5m
        labels:
          severity: warning
        annotations:
          summary: "High failure rate in bulk processing"
          description: "{{ $value | humanizePercentage }} of files are failing"
```

### Alert Tuning Notes

**Idle vs. Active Detection**:
- Most alerts use `urza_ingest_jobs_active > 0` to only fire during active processing
- Alerts on errors/failures fire regardless of idle state (failures are always bad)
- Resource alerts (DB pool, memory) fire regardless of idle state

**Adjusted Thresholds for 1-2 Daily Runs**:
- Longer `for` durations (10m instead of 2m) to avoid alerting during normal job completion
- Higher latency thresholds (30s instead of 10s) since jobs run infrequently
- Queue growth alerts require BOTH high queue depth AND active job

**Failure-Focused Alerts** (always fire):
- `IngestionJobFailed` - Any job failure
- `CatalogCardProcessingErrors` - Message processing errors
- `MarketBatchProcessingErrors` - Batch processing errors
- `ServiceDown` - Service unavailable
- `DatabaseConnectionPoolExhausted` - Resource exhaustion

**Performance Alerts** (only during active processing):
- `CatalogProcessingStalled` - Requires active job + queued messages + no processing
- `CatalogQueueGrowingContinuously` - Queue growing for 10+ minutes
- `CatalogHighLatency` - Slow processing during active job
- `MarketBatchProcessingSlow` - Slow batch processing

**Bulk Processing Alerts** (rarely used):
- Only fire if bulk metrics indicate a bulk job is running
- `BulkProcessingStalled` requires evidence of recent bulk activity before alerting on staleness

---

## Quick Reference - Most Important Queries

### `/start` Workflow Monitoring

**Active Ingestion Jobs**:
```promql
urza_ingest_jobs_active
```

**Catalog Card Processing Rate**:
```promql
rate(urza_catalog_messages_processed_total{type="card"}[1m])
```

**Catalog Queue Depth**:
```promql
urza_catalog_queue_depth{queue="card"}
```

**Job Progress (by job_id)**:
```logql
{app=~"urza-(ingestor|catalog)", job_id="abc-123"}
```

**Market E2E Latency (P90)**:
```promql
histogram_quantile(0.90, rate(urza_market_message_e2e_latency_seconds_bucket[5m]))
```

---

### Debugging

**Recent Errors (All Services)**:
```logql
{app=~"urza-.*", level="ERROR"} | logfmt
```

**Track Specific Card**:
```logql
{app="urza-catalog", oracle_id="550e8400-e29b-41d4-a716-446655440000"}
```

**Track Specific Set**:
```logql
{app="urza-catalog", set_code="lea"}
```

**Trace ID Lookup**:
```logql
{app=~"urza-.*"} |~ "traceId=<TRACE_ID>"
```

---

## Next Steps

1. **Create Dashboards**: Import these queries into Grafana dashboards
2. **Test with Live Data**: Start an ingestion job and verify all panels populate
3. **Set Alerts**: Configure Prometheus alerting rules
4. **Export Dashboards**: Save as JSON and commit to repo
5. **Share with Team**: Document how to use dashboards for troubleshooting

---

**Generated**: 2025-12-26
**Focus**: Production `/start` workflow (Ingestor → Catalog → Market)
**Observability Stack**: Prometheus + Loki + Zipkin + Grafana on Unraid (192.168.86.250)
