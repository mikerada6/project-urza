# Urza Gateway Service - Complete Guide

## 📚 Table of Contents

1. [What is an API Gateway?](#what-is-an-api-gateway)
2. [Why Use a Gateway?](#why-use-a-gateway)
3. [Architecture Overview](#architecture-overview)
4. [Getting Started](#getting-started)
5. [Route Configuration](#route-configuration)
6. [Unified Swagger Documentation](#unified-swagger-documentation)
7. [Features](#features)
8. [Testing the Gateway](#testing-the-gateway)
9. [Monitoring & Observability](#monitoring--observability)
10. [Production Considerations](#production-considerations)

---

## What is an API Gateway?

An **API Gateway** is a single entry point that sits in front of your microservices. It acts as a **reverse proxy** that routes client requests to the appropriate backend service.

**Without Gateway:**
```
Client → Ingestor (localhost:8084)
Client → Catalog (localhost:8081)
Client → Market (localhost:8082)
```

**With Gateway:**
```
Client → Gateway (localhost:8080) → Ingestor (8084)
                                  → Catalog (8081)
                                  → Market (8082)
```

**Think of it like a hotel concierge:**
- Guests (clients) don't need to know which room (service) to visit
- The concierge (gateway) directs them to the right place
- The concierge can also handle security, translations, etc.

---

## Why Use a Gateway?

### 1️⃣ **Single Entry Point**
- Clients only need to know **one URL**: `http://localhost:8080`
- No need to track which service owns which endpoint
- Simplifies client configuration (mobile apps, web frontends)

### 2️⃣ **Cross-Cutting Concerns**
Handle common functionality in **one place** instead of duplicating across services:

| Feature | Without Gateway | With Gateway |
|---------|----------------|--------------|
| JWT Authentication | 3 copies (Ingestor, Catalog, Market) | 1 copy (Gateway) |
| CORS Headers | 3 configurations | 1 configuration |
| Rate Limiting | 3 implementations | 1 implementation |
| Request Logging | 3 log formats | 1 unified format |

### 3️⃣ **Resilience Patterns**
- **Circuit Breaker**: Stop calling failing services (prevent cascading failures)
- **Retry Logic**: Automatically retry failed requests
- **Timeouts**: Prevent slow services from blocking clients
- **Fallback Responses**: Return friendly errors when services are down

### 4️⃣ **Routing & Load Balancing**
- Route `/api/prices/*` → Market service
- Route `/api/cards/*` → Catalog service
- Load balance across multiple instances (e.g., 3 Market instances)

### 5️⃣ **API Versioning**
- `/v1/prices/*` → Old Market implementation
- `/v2/prices/*` → New Market implementation
- Seamless migration without breaking clients

### 6️⃣ **Unified API Documentation**
- **One Swagger UI** to rule them all
- Browse all endpoints from all services in one place
- Clients don't need to visit 3 different Swagger UIs

---

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────────┐
│                        Client Applications                       │
│              (Web Frontend, Mobile App, Postman)                 │
└─────────────────────────┬───────────────────────────────────────┘
                          │ HTTP Request
                          ↓
┌─────────────────────────────────────────────────────────────────┐
│                     API Gateway (Port 8080)                      │
│  ┌────────────────────────────────────────────────────────────┐ │
│  │ Features:                                                   │ │
│  │ • Routing (path-based, header-based)                       │ │
│  │ • Circuit Breaker (Resilience4j)                           │ │
│  │ • Retry Logic (3 attempts with exponential backoff)        │ │
│  │ • CORS (allow all origins for dev)                         │ │
│  │ • Request Logging (timing, status codes)                   │ │
│  │ • Distributed Tracing (Zipkin integration)                 │ │
│  │ • Unified Swagger UI                                       │ │
│  └────────────────────────────────────────────────────────────┘ │
└───────┬───────────────────┬───────────────────┬─────────────────┘
        │                   │                   │
        ↓                   ↓                   ↓
┌───────────────┐   ┌───────────────┐   ┌───────────────┐
│   Ingestor    │   │    Catalog    │   │     Market    │
│   (8084)      │   │    (8081)     │   │     (8082)    │
├───────────────┤   ├───────────────┤   ├───────────────┤
│ /api/         │   │ /api/cards/** │   │ /api/prices/**│
│  ingestion/** │   │ /api/sets/**  │   │ /api/admin/** │
└───────────────┘   │ /api/images/**│   └───────────────┘
                    │ /api/symbols/*│
                    └───────────────┘
```

---

## Getting Started

### Prerequisites

Ensure all three services are running:

```bash
# Terminal 1: Start Ingestor
mvn spring-boot:run -pl urza-ingestor

# Terminal 2: Start Catalog
mvn spring-boot:run -pl urza-catalog

# Terminal 3: Start Market
mvn spring-boot:run -pl urza-market
```

### Start the Gateway

```bash
# Terminal 4: Start Gateway
mvn spring-boot:run -pl urza-gateway
```

**Expected logs:**
```
INFO  Netty started on port 8080
INFO  Started GatewayApplication in 3.2 seconds
DEBUG Mapped route 'ingestor-service' to http://localhost:8084
DEBUG Mapped route 'catalog-service' to http://localhost:8081
DEBUG Mapped route 'market-service' to http://localhost:8082
```

### Verify Gateway is Running

```bash
# Check gateway health
curl http://localhost:8080/actuator/health

# Check all downstream services
curl http://localhost:8080/health/services
```

**Expected response:**
```json
{
  "gateway": "UP",
  "services": {
    "ingestor": {"name": "Ingestor", "up": true, "status": "UP"},
    "catalog": {"name": "Catalog", "up": true, "status": "UP"},
    "market": {"name": "Market", "up": true, "status": "UP"}
  },
  "overallStatus": "HEALTHY"
}
```

---

## Route Configuration

### How Routing Works

The gateway uses **Spring Cloud Gateway** with **predicates** (matching rules) and **filters** (transformations).

**Example route:**
```yaml
- id: market-service
  uri: http://localhost:8082
  predicates:
    - Path=/api/prices/**, /api/admin/**
  filters:
    - name: CircuitBreaker
      args:
        name: marketCircuitBreaker
        fallbackUri: forward:/fallback/market
```

**Translation:**
- **Predicate**: If request path starts with `/api/prices/` or `/api/admin/`
- **URI**: Forward to `http://localhost:8082`
- **Filter**: Wrap in circuit breaker, fallback to `/fallback/market` if down

### Current Routes

| Route ID | Path Pattern | Destination | Purpose |
|----------|--------------|-------------|---------|
| `ingestor-service` | `/api/ingestion/**` | http://localhost:8084 | Bulk data ingestion |
| `catalog-service` | `/api/cards/**`, `/api/sets/**`, `/api/images/**`, `/api/symbols/**` | http://localhost:8081 | Card catalog queries |
| `market-service` | `/api/prices/**`, `/api/admin/**` | http://localhost:8082 | Price data & admin |

### Example Requests

**Before (direct to service):**
```bash
curl http://localhost:8082/api/prices/latest/abc-123-def-456
```

**After (through gateway):**
```bash
curl http://localhost:8080/api/prices/latest/abc-123-def-456
```

**Gateway automatically routes to Market service on port 8082!**

---

## Unified Swagger Documentation

### The "One Swagger to Rule Them All"

Access the unified Swagger UI:

```
http://localhost:8080/swagger-ui.html
```

**What you'll see:**

In the top-right dropdown, you can select:
- **Gateway** - Gateway's own endpoints (health checks, fallbacks)
- **Ingestor** - All ingestion endpoints
- **Catalog** - All card/set/image endpoints
- **Market** - All price endpoints

**How it works:**

1. Gateway fetches OpenAPI JSON from each service:
   - `http://localhost:8084/v3/api-docs` (Ingestor)
   - `http://localhost:8081/v3/api-docs` (Catalog)
   - `http://localhost:8082/v3/api-docs` (Market)

2. Gateway exposes them under rewritten paths:
   - `http://localhost:8080/ingestor/v3/api-docs`
   - `http://localhost:8080/catalog/v3/api-docs`
   - `http://localhost:8080/market/v3/api-docs`

3. Swagger UI dropdown lists all available services

4. When you execute a request, it goes through the gateway (with all filters applied)

**Benefits:**
- ✅ Single URL for API documentation
- ✅ Test all endpoints through gateway (includes CORS, tracing, circuit breakers)
- ✅ No need to remember which service owns which endpoint

---

## Features

### 1. Circuit Breaker (Resilience4j)

**Problem:** If Market service is down, should we keep calling it 1000 times/sec and waste resources?

**Solution:** Circuit breaker "opens" after detecting failures, immediately returning fallback response.

**Configuration:**
```yaml
slidingWindowSize: 10          # Evaluate last 10 requests
failureRateThreshold: 50       # Open if >50% fail
waitDurationInOpenState: 60s   # Stay open for 60 seconds
```

**States:**
- **CLOSED**: Normal operation, requests pass through
- **OPEN**: Service is down, return fallback immediately (no calls made)
- **HALF_OPEN**: Test if service recovered (allow 3 requests)

**Test it:**
```bash
# Stop Market service
# Then try calling through gateway
curl http://localhost:8080/api/prices/latest/abc-123

# Response:
{
  "success": false,
  "error": "Market service is currently unavailable. Please try again later.",
  "service": "urza-market",
  "timestamp": "2025-12-25T10:30:00"
}
```

### 2. Retry Logic

**Problem:** Transient network errors (brief hiccups) should be retried automatically.

**Solution:** Gateway retries GET requests up to 3 times with exponential backoff.

**Configuration:**
```yaml
retries: 3
statuses: BAD_GATEWAY, GATEWAY_TIMEOUT
methods: GET
backoff:
  firstBackoff: 50ms
  maxBackoff: 500ms
  factor: 2
```

**Retry sequence:**
1. Request fails (503 Bad Gateway)
2. Wait 50ms → Retry #1
3. Fails again → Wait 100ms → Retry #2
4. Fails again → Wait 200ms → Retry #3
5. If still failing, return error to client

**Why only GET?**
- GET is **idempotent** (safe to retry)
- POST/PUT/DELETE might have side effects (e.g., creating duplicate records)

### 3. CORS Configuration

**Problem:** Browser security prevents JavaScript from calling APIs on different domains.

**Solution:** Gateway adds CORS headers to all responses.

**Configuration:**
```yaml
globalcors:
  cors-configurations:
    '[/**]':
      allowedOrigins: "*"
      allowedMethods: [GET, POST, PUT, DELETE, PATCH, OPTIONS]
      allowedHeaders: "*"
      maxAge: 3600
```

**What this enables:**
- Frontend on `http://localhost:3000` can call Gateway on `http://localhost:8080`
- Browser won't block the request
- Preflight OPTIONS requests are handled automatically

### 4. Distributed Tracing

**Problem:** A request might touch 3 services. How do you trace it end-to-end?

**Solution:** Gateway generates a **trace ID** and propagates it to all downstream services.

**Flow:**
```
Client Request
    ↓
[Gateway] traceId=abc123 → Logs: [urza-gateway,abc123,span1]
    ↓
[Market]  traceId=abc123 → Logs: [urza-market,abc123,span2]
    ↓
Response
```

**View in Zipkin:**
```
http://localhost:9411
```

Search for `abc123` to see the full request flow across all services.

### 5. Request Logging

**Every request logs:**
- HTTP method
- Path
- Route ID (which service handled it)
- Response status code
- Duration (ms)

**Example logs:**
```
INFO Gateway request: GET /api/prices/latest/abc-123 -> Route: market-service
INFO Gateway response: GET /api/prices/latest/abc-123 -> Status: 200 | Duration: 45ms
```

### 6. Gateway Metrics

**Exposed via Prometheus:**
```
http://localhost:8080/actuator/prometheus
```

**Available metrics:**
- `gateway_requests_total` - Total requests per route
- `gateway_requests_seconds` - Request duration histogram
- `resilience4j_circuitbreaker_state` - Circuit breaker state (0=CLOSED, 1=OPEN)
- `resilience4j_circuitbreaker_calls_total` - Calls per circuit breaker

---

## Testing the Gateway

### 1. Test Routing

**Market Service (Prices):**
```bash
# Get latest price for a card
curl http://localhost:8080/api/prices/latest/abc-123-def-456

# Get price history
curl "http://localhost:8080/api/prices/history/abc-123-def-456?startDate=2025-01-01"

# Get market movers
curl "http://localhost:8080/api/prices/movers?direction=gainers&limit=10"
```

**Catalog Service (Cards):**
```bash
# Get card by ID
curl http://localhost:8080/api/cards/abc-123-def-456

# Search cards
curl "http://localhost:8080/api/cards/search?name=Lightning+Bolt"
```

**Ingestor Service (Ingestion):**
```bash
# Start ingestion job
curl -X POST http://localhost:8080/api/ingestion/start \
  -H "Content-Type: application/json" \
  -d '{"filePath": "/data/scryfall-cards.json"}'

# Check job status
curl http://localhost:8080/api/ingestion/status/{jobId}
```

### 2. Test Circuit Breaker

```bash
# Stop the Market service
# (Kill the mvn spring-boot:run process)

# Try calling Market endpoint
curl http://localhost:8080/api/prices/latest/abc-123

# Expected response (fallback):
{
  "success": false,
  "error": "Market service is currently unavailable. Please try again later.",
  "service": "urza-market",
  "timestamp": "2025-12-25T10:30:00"
}
```

### 3. Test Health Check

```bash
# Check all services
curl http://localhost:8080/health/services

# Response shows which services are UP/DOWN
{
  "gateway": "UP",
  "services": {
    "ingestor": {"name": "Ingestor", "up": true, "status": "UP"},
    "catalog": {"name": "Catalog", "up": false, "status": "DOWN - Connection refused"},
    "market": {"name": "Market", "up": true, "status": "UP"}
  },
  "overallStatus": "DEGRADED"
}
```

### 4. Test Swagger UI

1. Open browser: `http://localhost:8080/swagger-ui.html`
2. Top-right dropdown: Select **Market**
3. Expand `GET /api/prices/latest/{scryfallId}`
4. Click "Try it out"
5. Enter a Scryfall ID
6. Click "Execute"
7. See response below (routed through gateway!)

---

## Monitoring & Observability

### Gateway Logs

**Log pattern includes trace ID:**
```
INFO [urza-gateway,abc123,span1] Gateway request: GET /api/prices/latest/abc-123 -> Route: market-service
INFO [urza-gateway,abc123,span1] Gateway response: GET /api/prices/latest/abc-123 -> Status: 200 | Duration: 45ms
```

### Gateway Routes Actuator

**View all configured routes:**
```bash
curl http://localhost:8080/actuator/gateway/routes | jq
```

**Response:**
```json
[
  {
    "route_id": "market-service",
    "uri": "http://localhost:8082",
    "predicates": ["Path=/api/prices/**"],
    "filters": ["CircuitBreaker"]
  },
  ...
]
```

### Circuit Breaker Status

**Check circuit breaker state:**
```bash
curl http://localhost:8080/actuator/health | jq
```

**Response includes:**
```json
{
  "status": "UP",
  "components": {
    "circuitBreakers": {
      "status": "UP",
      "details": {
        "marketCircuitBreaker": {
          "state": "CLOSED",
          "failureRate": "0.0%"
        }
      }
    }
  }
}
```

### Zipkin Distributed Tracing

**View traces:**
```
http://localhost:9411
```

**Example trace:**
```
Client Request (200ms total)
├─ [urza-gateway] Gateway routing (5ms)
└─ [urza-market] Price query (195ms)
   ├─ DB query (180ms)
   └─ Response serialization (15ms)
```

### Prometheus Metrics

**Scrape endpoint:**
```
http://localhost:8080/actuator/prometheus
```

**Example queries:**

**Request rate per route:**
```promql
rate(gateway_requests_total[1m])
```

**P95 latency:**
```promql
histogram_quantile(0.95, rate(gateway_requests_seconds_bucket[5m]))
```

**Circuit breaker open events:**
```promql
increase(resilience4j_circuitbreaker_calls_total{kind="failed"}[5m])
```

---

## Production Considerations

### 1. Service Discovery (Optional)

Instead of hardcoded URLs (`http://localhost:8082`), use service discovery:

**Replace:**
```yaml
uri: http://localhost:8082
```

**With:**
```yaml
uri: lb://urza-market  # Load balance across all Market instances
```

**Requires:**
- Eureka server for service registry
- Each service registers itself on startup
- Gateway queries Eureka for available instances

### 2. Security (JWT Validation)

**Add to Gateway:**
```java
@Bean
public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
    return http
        .authorizeExchange(exchanges -> exchanges
            .pathMatchers("/actuator/**", "/swagger-ui.html").permitAll()
            .pathMatchers("/api/admin/**").hasRole("ADMIN")
            .anyExchange().authenticated()
        )
        .oauth2ResourceServer(oauth2 -> oauth2.jwt())
        .build();
}
```

**Benefit:** JWT validation happens once at the gateway, not in every service.

### 3. Rate Limiting

**Prevent abuse:**
```yaml
- name: RequestRateLimiter
  args:
    redis-rate-limiter.replenishRate: 100  # 100 requests/sec
    redis-rate-limiter.burstCapacity: 200  # Allow bursts up to 200
```

### 4. API Versioning

**Support multiple API versions:**
```yaml
# Route v1 to old Market implementation
- id: market-v1
  uri: http://localhost:8082
  predicates:
    - Path=/v1/prices/**
  filters:
    - RewritePath=/v1/prices/(?<segment>.*), /api/prices/$\{segment}

# Route v2 to new Market implementation
- id: market-v2
  uri: http://localhost:8092
  predicates:
    - Path=/v2/prices/**
```

### 5. Load Balancing

**Distribute load across multiple instances:**
```yaml
uri: lb://urza-market  # Load balance across 3 Market instances
```

**Spring Cloud LoadBalancer will round-robin between:**
- Market instance 1 (localhost:8082)
- Market instance 2 (localhost:8083)
- Market instance 3 (localhost:8084)

### 6. Timeouts

**Already configured:**
```yaml
timeLimiterConfig:
  timeoutDuration: 3s  # Fail fast if service takes >3s
```

**Prevents:** Slow services from blocking gateway threads.

### 7. CORS (Production)

**Development (current):**
```yaml
allowedOrigins: "*"  # Allow all
```

**Production:**
```yaml
allowedOrigins:
  - https://yourdomain.com
  - https://app.yourdomain.com
```

---

## Common Issues & Solutions

### Issue: Route not matching

**Symptom:** 404 Not Found when calling gateway

**Debug:**
```bash
# Check configured routes
curl http://localhost:8080/actuator/gateway/routes | jq

# Check gateway logs (DEBUG level)
# Should show: "Pattern /api/prices/** matches: true"
```

**Solution:** Ensure path pattern in application.yml matches your request path.

### Issue: Circuit breaker stuck open

**Symptom:** Getting fallback responses even though service is back up

**Solution:**
```bash
# Circuit breaker waits 60 seconds before trying again
# Wait for half-open state, or restart gateway to reset
```

### Issue: Swagger UI shows 404 for service endpoints

**Symptom:** Can see endpoints in Swagger, but executing returns 404

**Solution:** Ensure the service is running and gateway routes are correct.

```bash
# Test direct to service first
curl http://localhost:8082/api/prices/latest/abc-123

# Then test through gateway
curl http://localhost:8080/api/prices/latest/abc-123
```

### Issue: Trace IDs not propagating

**Symptom:** Gateway has trace ID, but downstream services don't

**Solution:** Ensure all services have tracing dependencies in pom.xml:
```xml
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-tracing-bridge-brave</artifactId>
</dependency>
```

---

## Quick Reference

### Endpoints

| URL | Purpose |
|-----|---------|
| `http://localhost:8080/swagger-ui.html` | Unified Swagger UI |
| `http://localhost:8080/actuator/health` | Gateway health |
| `http://localhost:8080/health/services` | All services health |
| `http://localhost:8080/actuator/gateway/routes` | View routes |
| `http://localhost:8080/actuator/prometheus` | Metrics |

### Service Routing

| Path Pattern | Destination | Port |
|--------------|-------------|------|
| `/api/ingestion/**` | Ingestor | 8084 |
| `/api/cards/**`, `/api/sets/**`, `/api/images/**`, `/api/symbols/**` | Catalog | 8081 |
| `/api/prices/**`, `/api/admin/**` | Market | 8082 |

### Configuration Files

| File | Purpose |
|------|---------|
| `application.yml` | Gateway routes, CORS, tracing |
| `GatewayConfig.java` | Circuit breaker config |
| `FallbackController.java` | Fallback responses when services down |
| `HealthController.java` | Health check for all services |

---

## Summary

**The Gateway provides:**

✅ **Single entry point** - Clients call `localhost:8080` for everything
✅ **Unified Swagger** - All API docs in one place
✅ **Circuit breaker** - Fail fast when services are down
✅ **Retry logic** - Automatically retry transient failures
✅ **CORS support** - Enable browser-based frontends
✅ **Distributed tracing** - End-to-end request tracking
✅ **Request logging** - Centralized observability
✅ **Health checks** - Monitor all downstream services
✅ **Prometheus metrics** - Production-ready monitoring

**Next steps:**
1. Start all services (Ingestor, Catalog, Market)
2. Start Gateway
3. Open `http://localhost:8080/swagger-ui.html`
4. Browse and test all endpoints through the unified UI!

---

**Last Updated:** 2025-12-25
**Spring Cloud Gateway Version:** 2023.0.0
**Status:** Production Ready
