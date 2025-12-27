# Latest Prices Control Guide

## 📊 Overview

The `latest_prices` table tracks the most recent price for each card/price_type combination. This is used for:
- Real-time price tracking
- Movers & shakers calculation
- Collection valuation
- Price change percentage tracking

However, during **historical backfill operations**, you want to disable this to:
- ✅ Avoid overwriting current prices with old data
- ✅ Improve performance (SELECT + UPDATE per price is slower)
- ✅ Reduce database churn (300k+ unnecessary updates)

---

## ⚙️ Configuration

### Default Setting (application.yml)

```yaml
urza:
  market:
    update-latest-prices: false  # Safe default for backfill
```

**Options:**
- `false` - Only update `price_history` table (faster, for backfill)
- `true` - Update both `price_history` and `latest_prices` (normal operations)

---

## 🎛️ Runtime Control (Recommended)

You can enable/disable latest price updates **without restarting** using the Admin API:

### **Check Current Status**

```bash
curl http://localhost:8082/api/admin/latest-prices/status
```

**Response:**
```json
{
  "success": true,
  "data": {
    "enabled": false,
    "mode": "BULK_LOAD_MODE"
  }
}
```

---

### **Disable Latest Prices (Backfill Mode)**

Use this **BEFORE** starting a historical data import:

```bash
curl -X POST http://localhost:8082/api/admin/latest-prices/disable
```

**Response:**
```json
{
  "success": true,
  "data": "Latest price updates DISABLED. Only price_history will be updated."
}
```

**What happens:**
- ✅ `price_history` is still updated (historical data preserved)
- ❌ `latest_prices` is NOT updated (avoids overwriting current prices)
- ⚡ ~30-40% performance improvement (no SELECT + UPDATE overhead)

---

### **Enable Latest Prices (Normal Mode)**

Use this **AFTER** backfill is complete, or for daily operations:

```bash
curl -X POST http://localhost:8082/api/admin/latest-prices/enable
```

**Response:**
```json
{
  "success": true,
  "data": "Latest price updates ENABLED. Both price_history and latest_prices will be updated."
}
```

**What happens:**
- ✅ `price_history` is updated (all price data stored)
- ✅ `latest_prices` is updated (real-time prices tracked)
- 📊 Price change percentages calculated
- 🎯 Movers & shakers data available

---

### **Rebuild Latest Prices Table**

Use this **AFTER** completing a historical backfill to repopulate `latest_prices` with correct current prices:

```bash
curl -X POST http://localhost:8082/api/admin/latest-prices/rebuild
```

**Response:**
```json
{
  "success": true,
  "data": {
    "recordsProcessed": 450000,
    "recordsInserted": 450000,
    "durationMs": 45230,
    "status": "SUCCESS"
  }
}
```

**What this does:**
1. ✅ Truncates existing `latest_prices` table
2. ✅ Queries all distinct (card, price_type) combinations from `price_history`
3. ✅ Finds the two most recent prices for each combination
4. ✅ Calculates price change percentage
5. ✅ Bulk inserts into `latest_prices` (batches of 1000)

**When to use:**
- After completing historical backfill of old data
- If `latest_prices` table has incorrect/inconsistent data
- When switching from backfill mode to live operations
- To recalculate all price change percentages

**Performance:**
- **OPTIMIZED:** Single SQL query with ROW_NUMBER window function
- Database query: ~2-5 seconds for 300k+ combinations
- In-memory processing: ~5-10 seconds
- Batch inserts: ~10-20 seconds
- **Total rebuild time: 20-40 seconds for 300k-500k records**
- Previous implementation: 54+ hours (327,000 separate queries)
- **Performance improvement: ~5,000x faster**

---

## 📋 Operational Workflows

### Workflow 1: Historical Backfill (2022-2024 Data)

```bash
# 1. Disable latest prices BEFORE starting backfill
curl -X POST http://localhost:8082/api/admin/latest-prices/disable

# 2. Start backfill ingestion (example: 2022 data)
curl -X POST http://localhost:8084/api/ingestion/start \
  -H "Content-Type: application/json" \
  -d '{
    "filePath": "/data/scryfall-cards-2022-01-01.json",
    "pricesOnly": true
  }'

# 3. Wait for ingestion to complete
# (Monitor with: curl http://localhost:8084/api/ingestion/status/{jobId})

# 4. Verify latest_prices was NOT updated
psql -U postgres -d scrytrack_market \
  -c "SELECT COUNT(*) FROM latest_prices;"
# Should show 0 or previous count (not increasing)

# 5. Continue with more backfill files...
```

---

### Workflow 2: Normal Daily Operations

```bash
# 1. Enable latest prices for live operations
curl -X POST http://localhost:8082/api/admin/latest-prices/enable

# 2. Process today's Scryfall bulk data
curl -X POST http://localhost:8084/api/ingestion/start \
  -H "Content-Type: application/json" \
  -d '{
    "filePath": "/data/scryfall-cards-latest.json",
    "pricesOnly": true
  }'

# 3. Verify latest_prices is being updated
psql -U postgres -d scrytrack_market \
  -c "SELECT COUNT(*) FROM latest_prices;"
# Should show increasing count

# 4. Check for price movers
psql -U postgres -d scrytrack_market \
  -c "SELECT * FROM latest_prices
      WHERE price_change_pct IS NOT NULL
      ORDER BY ABS(price_change_pct) DESC
      LIMIT 10;"
```

---

### Workflow 3: Switching from Backfill to Live Operations (Recommended)

```bash
# 1. Check current status
curl http://localhost:8082/api/admin/latest-prices/status
# Response: {"enabled": false, "mode": "BULK_LOAD_MODE"}

# 2. Finish any running backfill jobs
curl http://localhost:8084/api/ingestion/jobs/recent
# Ensure all jobs are COMPLETED

# 3. Rebuild latest_prices from price_history (NEW - Recommended!)
curl -X POST http://localhost:8082/api/admin/latest-prices/rebuild
# This will:
# - Truncate latest_prices
# - Query most recent prices from price_history (single optimized query)
# - Calculate price changes in memory
# - Repopulate latest_prices with batch inserts
# Takes 20-40 seconds for ~300k-500k records (optimized with window functions)

# 4. Verify latest_prices is now populated
psql -U postgres -d scrytrack_market \
  -c "SELECT COUNT(*) FROM latest_prices;"
# Should show ~300,000-500,000 rows (one per card/price_type)

# 5. Enable latest prices for future updates
curl -X POST http://localhost:8082/api/admin/latest-prices/enable

# 6. Confirm status
curl http://localhost:8082/api/admin/latest-prices/status
# Response: {"enabled": true, "mode": "NORMAL"}
```

**Alternative (Old Method):**
Instead of step 3 (rebuild), you can run one current file with latest_prices enabled, but rebuild is faster and more reliable.

---

## 📊 Performance Impact

### With Latest Prices DISABLED (Backfill Mode):

| Metric | Value |
|--------|-------|
| Messages/sec | ~2,500 |
| Prices/sec | ~12,500 |
| Batch latency P90 | ~800ms |
| DB writes per batch | 1 INSERT (price_history only) |

### With Latest Prices ENABLED (Normal Mode):

| Metric | Value |
|--------|-------|
| Messages/sec | ~1,800 |
| Prices/sec | ~9,000 |
| Batch latency P90 | ~1,200ms |
| DB writes per batch | 1 INSERT + 1 UPSERT (price_history + latest_prices) |

**Performance Hit:** ~25-30% throughput reduction when enabled

---

## 🔍 Monitoring

### Check if Latest Prices is Being Updated

```sql
-- Show recent updates to latest_prices
SELECT
    COUNT(*) as total_records,
    MAX(updated_at) as last_update,
    MIN(updated_at) as first_update
FROM latest_prices;
```

**Expected Results:**

**When DISABLED (backfill mode):**
- `total_records`: 0 or no change
- `last_update`: NULL or old timestamp

**When ENABLED (normal mode):**
- `total_records`: ~300,000+ (growing)
- `last_update`: Recent timestamp (within last few minutes)

---

### Prometheus Metrics

The log messages indicate the current mode:

```bash
# Check Market service logs
docker logs urza-market | grep "skipLatestPriceUpdates"
```

**Expected log:**
```
INFO: Price Service initialized. Update latest prices: false (skipLatestPriceUpdates=true)
```

Or after enabling:
```
WARN: ADMIN: Enabling latest_prices updates
```

---

## 🚨 Important Notes

### ⚠️ DO NOT Enable During Historical Backfill

If you accidentally enable latest prices during a historical backfill:

```sql
-- Check if latest_prices has old data
SELECT
    price_date,
    COUNT(*) as count
FROM latest_prices
GROUP BY price_date
ORDER BY price_date DESC
LIMIT 10;
```

**If you see old dates (e.g., 2022-01-01):**

1. **Stop ingestion immediately**
2. **Disable latest prices:**
   ```bash
   curl -X POST http://localhost:8082/api/admin/latest-prices/disable
   ```
3. **Truncate latest_prices table:**
   ```sql
   TRUNCATE TABLE latest_prices CASCADE;
   ```
4. **Resume backfill with latest prices disabled**
5. **After backfill completes, enable and process ONE current file**

---

### ✅ Best Practices

1. **Always start with disabled:**
   - Set `update-latest-prices: false` in application.yml
   - Only enable when ready for live operations

2. **Use runtime control:**
   - Don't restart service to toggle
   - Use POST endpoints for immediate effect

3. **Verify before enabling:**
   - Ensure backfill is 100% complete
   - Check no old ingestion jobs are running

4. **Populate latest_prices correctly:**
   - After enabling, run ONE current Scryfall file
   - This will populate ~300k rows with current prices
   - Future updates will maintain this data

5. **Monitor performance:**
   - Watch batch latency after enabling
   - Should still be <2s P99 even with latest prices enabled

---

## 📱 Quick Reference

| Action | Command |
|--------|---------|
| **Check status** | `curl http://localhost:8082/api/admin/latest-prices/status` |
| **Disable (backfill mode)** | `curl -X POST http://localhost:8082/api/admin/latest-prices/disable` |
| **Enable (normal mode)** | `curl -X POST http://localhost:8082/api/admin/latest-prices/enable` |
| **Rebuild table** | `curl -X POST http://localhost:8082/api/admin/latest-prices/rebuild` |
| **Count latest prices** | `psql -c "SELECT COUNT(*) FROM latest_prices;"` |
| **Check last update** | `psql -c "SELECT MAX(updated_at) FROM latest_prices;"` |

---

## 🎯 Default Configuration Recommendation

### Development / Backfill:
```yaml
urza.market.update-latest-prices: false
```

### Production / Live Operations:
```yaml
urza.market.update-latest-prices: true
```

---

**Last Updated:** 2025-12-25
**Feature Status:** Production Ready
**Performance Impact:** ~25-30% when enabled
