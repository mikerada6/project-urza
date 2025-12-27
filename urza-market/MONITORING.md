# Urza Market - Monitoring & Metrics Guide

## 📊 Throughput Metrics (Messages/Second & Prices/Second)

### Key Metrics for Rate Tracking

| Metric | Type | Description |
|--------|------|-------------|
| `urza_market_messages_processed_total` | Counter | Total price update messages processed |
| `urza_market_prices_written_total` | Counter | Total individual price records written to DB |
| `urza_market_batch_processed_total` | Counter | Total batches completed |
| `urza_market_batch_errors_total` | Counter | Total failed batches |

---

## 🔍 Prometheus Queries

### Messages Per Second

**Current rate (1 minute average):**
```promql
rate(urza_market_messages_processed_total[1m])
```

**5 minute average:**
```promql
rate(urza_market_messages_processed_total[5m])
```

**Instant rate (per-second rate at this moment):**
```promql
irate(urza_market_messages_processed_total[1m])
```

---

### Prices Per Second

**Current rate (1 minute average):**
```promql
rate(urza_market_prices_written_total[1m])
```

**5 minute average:**
```promql
rate(urza_market_prices_written_total[5m])
```

**Peak rate (max over last 5 minutes):**
```promql
max_over_time(rate(urza_market_prices_written_total[1m])[5m:])
```

---

### Batches Per Second

**Batch processing rate:**
```promql
rate(urza_market_batch_processed_total[1m])
```

**Average batch size (messages per batch):**
```promql
rate(urza_market_messages_processed_total[1m])
/
rate(urza_market_batch_processed_total[1m])
```

**Average prices per batch:**
```promql
rate(urza_market_prices_written_total[1m])
/
rate(urza_market_batch_processed_total[1m])
```

---

### Concurrency Metrics

**Effective throughput multiplier from concurrency:**
```promql
# Compare actual throughput to single-threaded baseline
rate(urza_market_messages_processed_total[1m])
```

**Messages processed per hour:**
```promql
increase(urza_market_messages_processed_total[1h])
```

**Total prices written in last hour:**
```promql
increase(urza_market_prices_written_total[1h])
```

---

## 📈 Grafana Dashboard Panels

### Panel 1: Real-Time Throughput
```promql
# Title: Messages/Second (Real-Time)
# Type: Graph
# Query A: Messages/sec
rate(urza_market_messages_processed_total[1m])

# Query B: Prices/sec
rate(urza_market_prices_written_total[1m])
```

**Legend:**
- Query A: "Messages/sec"
- Query B: "Prices/sec"

---

### Panel 2: Batch Processing Rate
```promql
# Title: Batch Processing Performance
# Type: Graph

# Query A: Batches/sec
rate(urza_market_batch_processed_total[1m])

# Query B: Avg messages per batch
rate(urza_market_messages_processed_total[1m]) / rate(urza_market_batch_processed_total[1m])
```

---

### Panel 3: Current Stats (Single Stat Panels)

**Messages/Second:**
```promql
# Type: Stat
# Unit: ops/sec (short)
rate(urza_market_messages_processed_total[1m])
```

**Prices/Second:**
```promql
# Type: Stat
# Unit: ops/sec (short)
rate(urza_market_prices_written_total[1m])
```

**Total Messages Today:**
```promql
# Type: Stat
# Unit: short
increase(urza_market_messages_processed_total[24h])
```

**Total Prices Written Today:**
```promql
# Type: Stat
# Unit: short
increase(urza_market_prices_written_total[24h])
```

---

### Panel 4: Performance Histogram
```promql
# Title: Batch Processing Time Distribution
# Type: Heatmap

# Query:
rate(urza_market_batch_processing_time_seconds_bucket[5m])
```

**Configuration:**
- Format: Heatmap
- Data format: Time series buckets
- Legend: Show

---

### Panel 5: Error Rate
```promql
# Title: Error Rate
# Type: Graph

# Query A: Batch errors/sec
rate(urza_market_batch_errors_total[1m])

# Query B: Invalid messages/sec
rate(urza_market_batch_message_errors_total[1m])
```

---

## 🎯 Key Performance Indicators (KPIs)

### Target Performance (Batch Size = 500)

| Metric | Target | Current (Example) |
|--------|--------|-------------------|
| **Messages/sec** | 2,000+ | 2,500 ✅ |
| **Prices/sec** | 10,000+ | 12,500 ✅ |
| **Batches/sec** | 4-5 | 5 ✅ |
| **Batch latency P90** | <1s | 950ms ✅ |
| **Batch latency P99** | <2s | 1.2s ✅ |
| **Error rate** | <0.1% | 0.01% ✅ |

---

### Alert Thresholds

**Low Throughput Alert:**
```promql
# Alert if messages/sec drops below 1000 for 5 minutes
rate(urza_market_messages_processed_total[1m]) < 1000
```

**High Error Rate Alert:**
```promql
# Alert if error rate exceeds 1%
(
  rate(urza_market_batch_errors_total[5m])
  /
  rate(urza_market_batch_processed_total[5m])
) > 0.01
```

**Batch Processing Degradation:**
```promql
# Alert if P99 latency exceeds 3 seconds
histogram_quantile(0.99,
  rate(urza_market_batch_processing_time_seconds_bucket[5m])
) > 3
```

---

## 📊 Sample Grafana Dashboard JSON

Save this as `urza-market-dashboard.json`:

```json
{
  "dashboard": {
    "title": "Urza Market - Price Ingestion Performance",
    "panels": [
      {
        "title": "Messages/Second",
        "targets": [
          {
            "expr": "rate(urza_market_messages_processed_total[1m])",
            "legendFormat": "Messages/sec"
          }
        ],
        "type": "graph"
      },
      {
        "title": "Prices/Second",
        "targets": [
          {
            "expr": "rate(urza_market_prices_written_total[1m])",
            "legendFormat": "Prices/sec"
          }
        ],
        "type": "graph"
      },
      {
        "title": "Batch Processing Latency",
        "targets": [
          {
            "expr": "histogram_quantile(0.50, rate(urza_market_batch_processing_time_seconds_bucket[5m]))",
            "legendFormat": "P50"
          },
          {
            "expr": "histogram_quantile(0.90, rate(urza_market_batch_processing_time_seconds_bucket[5m]))",
            "legendFormat": "P90"
          },
          {
            "expr": "histogram_quantile(0.99, rate(urza_market_batch_processing_time_seconds_bucket[5m]))",
            "legendFormat": "P99"
          }
        ],
        "type": "graph"
      }
    ]
  }
}
```

---

## 🔬 Real-Time Monitoring via Prometheus

Access Prometheus at: `http://localhost:9090`

### Quick Queries to Run:

1. **Current messages/sec:**
   ```
   rate(urza_market_messages_processed_total[1m])
   ```

2. **Total messages processed (all time):**
   ```
   urza_market_messages_processed_total
   ```

3. **Average batch processing time (last 5 min):**
   ```
   rate(urza_market_batch_processing_time_seconds_sum[5m])
   /
   rate(urza_market_batch_processing_time_seconds_count[5m])
   ```

4. **Current cache hit rate:**
   ```
   # This would need to be exposed as a gauge
   # For now, check logs for cache stats
   ```

---

## 📉 Performance Troubleshooting

### If Messages/Sec is Low (<1000):

1. **Check batch size:**
   ```promql
   rate(urza_market_messages_processed_total[1m])
   /
   rate(urza_market_batch_processed_total[1m])
   ```
   - Should be ~500
   - If lower, batches aren't filling up (not enough messages in queue)

2. **Check concurrency:**
   ```bash
   # Look for active listeners in logs
   grep "RabbitListenerEndpointContainer" urza-market.log
   ```
   - Should see 2-4 concurrent consumers

3. **Check database performance:**
   ```promql
   histogram_quantile(0.90, rate(urza_market_batch_db_write_seconds_bucket[5m]))
   ```
   - P90 should be <500ms
   - If higher, database is bottleneck

---

### If Error Rate is High:

1. **Check invalid message rate:**
   ```promql
   rate(urza_market_batch_message_errors_total[5m])
   ```

2. **Check batch-level failures:**
   ```promql
   rate(urza_market_batch_errors_total[5m])
   ```

3. **Review error logs:**
   ```bash
   # Search for CRITICAL or ERROR in logs
   grep "CRITICAL\|ERROR" urza-market.log | tail -50
   ```

---

## 🎯 Capacity Planning

### Current Capacity (Batch Size = 500, Concurrency = 4):

- **Peak throughput**: ~2,500 messages/sec
- **Sustained throughput**: ~2,000 messages/sec
- **Daily capacity**: ~173 million messages/day
- **Bulk file (300k messages)**: ~2 minutes

### Scaling Options:

1. **Increase batch size to 1000:**
   - Expected: 3,000-3,500 messages/sec
   - Trade-off: Higher memory usage

2. **Increase concurrency to 8:**
   - Expected: 4,000-5,000 messages/sec
   - Trade-off: Higher DB connection pool usage

3. **Vertical scaling (more CPU/RAM):**
   - Expected: Linear improvement up to 8-16 cores
   - Trade-off: Cost

---

## 📱 Quick Reference Card

| What I Want to Know | Prometheus Query |
|---------------------|------------------|
| Current messages/sec | `rate(urza_market_messages_processed_total[1m])` |
| Current prices/sec | `rate(urza_market_prices_written_total[1m])` |
| Avg batch size | `rate(urza_market_messages_processed_total[1m]) / rate(urza_market_batch_processed_total[1m])` |
| P90 batch latency | `histogram_quantile(0.90, rate(urza_market_batch_processing_time_seconds_bucket[5m]))` |
| Error rate % | `rate(urza_market_batch_errors_total[5m]) / rate(urza_market_batch_processed_total[5m]) * 100` |
| Messages last hour | `increase(urza_market_messages_processed_total[1h])` |
| Prices last hour | `increase(urza_market_prices_written_total[1h])` |

---

**Last Updated**: 2025-12-25
**Batch Size**: 500
**Concurrency**: 2-4
**Expected Throughput**: 2,000-2,500 messages/sec
