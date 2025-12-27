# Prometheus Configuration for Unraid Server

This document contains the Prometheus scrape configuration needed on your Unraid server to collect metrics from all Project Urza services running on your development machine.

---

## Prometheus Configuration File

Add this to your Prometheus configuration on the Unraid server (typically `/etc/prometheus/prometheus.yml` or similar):

```yaml
# Global config
global:
  scrape_interval: 15s      # Scrape targets every 15 seconds
  evaluation_interval: 15s  # Evaluate rules every 15 seconds
  external_labels:
    cluster: 'urza-dev'
    environment: 'development'

# Alerting configuration (optional)
alerting:
  alertmanagers:
    - static_configs:
        - targets: ['localhost:9093']  # If you have Alertmanager running

# Load rules once and periodically evaluate them
rule_files:
  - "alert.rules.yml"  # Alert rules defined in GRAFANA_DASHBOARDS.md

# Scrape configurations
scrape_configs:
  # Prometheus self-monitoring
  - job_name: 'prometheus'
    static_configs:
      - targets: ['localhost:9090']

  # Project Urza Services
  # Development machine IP: 192.168.91.108

  - job_name: 'urza-ingestor'
    metrics_path: '/actuator/prometheus'
    static_configs:
      - targets: ['192.168.91.108:8084']
        labels:
          service: 'ingestor'
          application: 'urza-ingestor'
    scrape_interval: 10s  # More frequent for active ingestion monitoring

  - job_name: 'urza-catalog'
    metrics_path: '/actuator/prometheus'
    static_configs:
      - targets: ['192.168.91.108:8081']
        labels:
          service: 'catalog'
          application: 'urza-catalog'

  - job_name: 'urza-market'
    metrics_path: '/actuator/prometheus'
    static_configs:
      - targets: ['192.168.91.108:8082']
        labels:
          service: 'market'
          application: 'urza-market'
    scrape_interval: 10s  # More frequent for batch processing monitoring

  - job_name: 'urza-collection'
    metrics_path: '/actuator/prometheus'
    static_configs:
      - targets: ['192.168.91.108:8083']
        labels:
          service: 'collection'
          application: 'urza-collection'

  - job_name: 'urza-user'
    metrics_path: '/actuator/prometheus'
    static_configs:
      - targets: ['192.168.91.108:8086']
        labels:
          service: 'user'
          application: 'urza-user'

  - job_name: 'urza-gateway'
    metrics_path: '/actuator/prometheus'
    static_configs:
      - targets: ['192.168.91.108:8080']
        labels:
          service: 'gateway'
          application: 'urza-gateway'

  # RabbitMQ (if you have rabbitmq_exporter installed on Unraid)
  - job_name: 'rabbitmq'
    static_configs:
      - targets: ['localhost:15692']  # RabbitMQ Prometheus plugin port
        labels:
          service: 'rabbitmq'

  # PostgreSQL (if you have postgres_exporter installed on Unraid)
  - job_name: 'postgresql'
    static_configs:
      - targets: ['localhost:9187']  # postgres_exporter port
        labels:
          service: 'postgresql'
```

---

## Important Notes

### 1. Development Machine IP Configuration

**Your Development Machine IP**: `192.168.91.108`

**Note**: You have two network interfaces:
- `192.168.91.108` - Main network adapter (used in this config)
- `172.23.112.1` - Virtual adapter (WSL/Hyper-V/Docker - not used)

The configuration above uses `192.168.91.108` which should be reachable from your Unraid server at `192.168.86.250`.

**Verify Network Connectivity**:
From your Unraid server, test if the dev machine is reachable:
```bash
# From Unraid server
ping 192.168.91.108

# Test specific service port
curl http://192.168.91.108:8084/actuator/prometheus
```

If the subnets (192.168.86.x vs 192.168.91.x) cause routing issues, you may need to:
1. Check your router's routing table
2. Ensure both devices are on the same VLAN
3. Use the Ethernet IP instead of WiFi (or vice versa)

### 2. Service Availability

Prometheus will only scrape services that are **currently running**. If a service is down, it will show as `up=0` in Prometheus.

To verify a service is exposing metrics:
```bash
curl http://localhost:8084/actuator/prometheus
```

Expected output: Raw Prometheus metrics text format.

### 3. Firewall Configuration

**On Windows Development Machine**, ensure Windows Firewall allows inbound connections on service ports:

```powershell
# Allow Ingestor (8084)
New-NetFirewallRule -DisplayName "Urza Ingestor" -Direction Inbound -LocalPort 8084 -Protocol TCP -Action Allow

# Allow Catalog (8081)
New-NetFirewallRule -DisplayName "Urza Catalog" -Direction Inbound -LocalPort 8081 -Protocol TCP -Action Allow

# Allow Market (8082)
New-NetFirewallRule -DisplayName "Urza Market" -Direction Inbound -LocalPort 8082 -Protocol TCP -Action Allow

# Allow Collection (8083)
New-NetFirewallRule -DisplayName "Urza Collection" -Direction Inbound -LocalPort 8083 -Protocol TCP -Action Allow

# Allow User (8086)
New-NetFirewallRule -DisplayName "Urza User" -Direction Inbound -LocalPort 8086 -Protocol TCP -Action Allow

# Allow Gateway (8080)
New-NetFirewallRule -DisplayName "Urza Gateway" -Direction Inbound -LocalPort 8080 -Protocol TCP -Action Allow
```

Or manually:
1. Windows Defender Firewall → Advanced Settings
2. Inbound Rules → New Rule
3. Port → TCP → Specific Ports: 8080,8081,8082,8083,8084,8086
4. Allow the connection
5. Apply to Domain, Private, Public (as needed)

---

## Alert Rules File

Create `/etc/prometheus/alert.rules.yml` on your Unraid server with the rules from `GRAFANA_DASHBOARDS.md`:

```yaml
groups:
  - name: urza_alerts
    interval: 30s
    rules:
      # Market Service - Slow Processing
      - alert: MarketBatchProcessingSlow
        expr: |
          histogram_quantile(0.90,
            rate(urza_market_batch_processing_time_seconds_bucket[5m])) > 2
        for: 5m
        labels:
          severity: warning
          service: market
        annotations:
          summary: "Market service batch processing is slow"
          description: "P90 batch processing time is {{ $value }}s (threshold: 2s)"

      # Market Service - High Error Rate
      - alert: MarketBatchErrors
        expr: rate(urza_market_batch_errors_total[5m]) > 0
        for: 2m
        labels:
          severity: critical
          service: market
        annotations:
          summary: "Market service batch processing failures"
          description: "{{ $value }} batch errors per second"

      # Bulk Ingestion - Queue Backed Up
      - alert: BulkQueueBackedUp
        expr: urza_bulk_queue_depth > 50000
        for: 10m
        labels:
          severity: warning
          service: ingestor
        annotations:
          summary: "RabbitMQ queue depth is high during bulk ingestion"
          description: "Queue depth: {{ $value }} messages (threshold: 50,000)"

      # Service Down
      - alert: ServiceDown
        expr: up{job=~"urza-.*"} == 0
        for: 1m
        labels:
          severity: critical
        annotations:
          summary: "Urza service {{ $labels.job }} is down"
          description: "Service has been unreachable for more than 1 minute"

      # JVM Memory High
      - alert: HighHeapUsage
        expr: |
          (jvm_memory_used_bytes{area="heap", job=~"urza-.*"} /
           jvm_memory_max_bytes{area="heap", job=~"urza-.*"}) * 100 > 85
        for: 5m
        labels:
          severity: warning
        annotations:
          summary: "High JVM heap usage on {{ $labels.application }}"
          description: "Heap usage: {{ $value | humanizePercentage }} (threshold: 85%)"

      # HTTP 5xx Errors
      - alert: HighServerErrorRate
        expr: |
          rate(http_server_requests_seconds_count{status=~"5..", job=~"urza-.*"}[5m]) > 1
        for: 2m
        labels:
          severity: warning
        annotations:
          summary: "High 5xx error rate on {{ $labels.application }}"
          description: "{{ $value }} server errors per second on {{ $labels.uri }}"

      # RabbitMQ Queue Growth
      - alert: RabbitMQQueueGrowth
        expr: |
          deriv(rabbitmq_queue_messages{queue=~"urza.*"}[5m]) > 100
        for: 5m
        labels:
          severity: warning
        annotations:
          summary: "RabbitMQ queue {{ $labels.queue }} is growing rapidly"
          description: "Queue growing at {{ $value }} messages/sec"

      # Bulk Ingestion - File Processing Slow
      - alert: BulkFileProcessingSlow
        expr: |
          histogram_quantile(0.90,
            rate(urza_bulk_file_processing_time_seconds_bucket[10m])) > 600
        for: 10m
        labels:
          severity: warning
          service: ingestor
        annotations:
          summary: "Bulk file processing is slow"
          description: "P90 file processing time is {{ $value | humanizeDuration }} (threshold: 10 minutes)"
```

---

## Reload Prometheus Configuration

After updating the configuration on your Unraid server:

**Option 1: Reload (no downtime)**:
```bash
# Send reload signal to Prometheus
curl -X POST http://192.168.86.250:9090/-/reload
```

**Option 2: Restart Prometheus**:
```bash
# If running via systemd
sudo systemctl restart prometheus

# If running in Docker
docker restart prometheus
```

---

## Verify Configuration

### 1. Check Targets in Prometheus UI

Navigate to: `http://192.168.86.250:9090/targets`

You should see all `urza-*` jobs listed with their status:
- **UP** (green) - Service is running and responding
- **DOWN** (red) - Service is not reachable

### 2. Test Query

In Prometheus UI (`http://192.168.86.250:9090/graph`), run:

```promql
up{job=~"urza-.*"}
```

Expected result:
```
up{job="urza-ingestor", instance="192.168.91.108:8084"} = 1
up{job="urza-catalog", instance="192.168.91.108:8081"} = 1
up{job="urza-market", instance="192.168.91.108:8082"} = 1
...
```

### 3. Test Custom Metrics

```promql
urza_bulk_files_processed_total
urza_market_messages_processed_total
```

If these return "No data", verify:
1. Service is running (`mvn spring-boot:run -pl urza-ingestor`)
2. Metrics endpoint is accessible (`curl http://localhost:8084/actuator/prometheus`)
3. Prometheus has scraped at least once (wait 15 seconds)

---

## Optional: Service Discovery

For automatic service discovery (instead of static IPs), you can use:

### File-based Service Discovery

**On Unraid Server**, create `/etc/prometheus/targets/urza-services.json`:

```json
[
  {
    "targets": [
      "192.168.91.108:8084",
      "192.168.91.108:8081",
      "192.168.91.108:8082",
      "192.168.91.108:8083",
      "192.168.91.108:8086",
      "192.168.91.108:8080"
    ],
    "labels": {
      "environment": "development",
      "cluster": "urza-dev"
    }
  }
]
```

**In prometheus.yml**:
```yaml
scrape_configs:
  - job_name: 'urza-services'
    metrics_path: '/actuator/prometheus'
    file_sd_configs:
      - files:
          - '/etc/prometheus/targets/urza-services.json'
        refresh_interval: 30s
```

This allows you to update targets without reloading Prometheus.

---

## Retention Configuration

Configure data retention based on disk space:

```yaml
# In prometheus.yml or command-line flags
global:
  # Keep data for 30 days
  storage:
    tsdb:
      retention.time: 30d
      retention.size: 50GB  # Or whatever fits your disk
```

For bulk ingestion historical analysis, consider longer retention (60-90 days).

---

## Testing Checklist

- [ ] Prometheus configuration updated with your dev machine IP
- [ ] Prometheus reloaded/restarted
- [ ] Firewall rules added on dev machine
- [ ] All services showing as UP in Prometheus targets
- [ ] Custom metrics appearing in Prometheus queries
- [ ] Alert rules loaded and firing (test by intentionally breaking something)
- [ ] Grafana connected to Prometheus data source
- [ ] Dashboards created from GRAFANA_DASHBOARDS.md queries

---

**Last Updated**: 2025-12-26
**Prometheus Version**: 2.x
**Unraid Server**: 192.168.86.250:9090
