# Gateway Architecture

## Request Flow Diagram

```
┌─────────────────────────────────────────────────────────────────┐
│                         CLIENT REQUEST                           │
│              GET http://localhost:8080/api/prices/latest/abc123  │
└───────────────────────────┬─────────────────────────────────────┘
                            │
                            ↓
┌─────────────────────────────────────────────────────────────────┐
│                  GATEWAY (Port 8080)                             │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ 1. CORS Filter                                            │  │
│  │    - Add CORS headers                                     │  │
│  │    - Allow origins: *                                     │  │
│  └───────────────────────────────────────────────────────────┘  │
│                            ↓                                     │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ 2. Logging Filter (Custom)                                │  │
│  │    - Log: "Gateway request: GET /api/prices/latest/..."   │  │
│  │    - Start timer                                          │  │
│  └───────────────────────────────────────────────────────────┘  │
│                            ↓                                     │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ 3. Distributed Tracing                                    │  │
│  │    - Generate trace ID: abc123                            │  │
│  │    - Add to headers: X-B3-TraceId=abc123                  │  │
│  └───────────────────────────────────────────────────────────┘  │
│                            ↓                                     │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ 4. Route Matching                                         │  │
│  │    - Path: /api/prices/latest/abc123                      │  │
│  │    - Matches: market-service route                        │  │
│  │    - Destination: http://localhost:8082                   │  │
│  └───────────────────────────────────────────────────────────┘  │
│                            ↓                                     │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ 5. Circuit Breaker (Resilience4j)                         │  │
│  │    - State: CLOSED (service healthy)                      │  │
│  │    - Allow request to pass                                │  │
│  │    - If fails: count failure (5/10 required to open)      │  │
│  └───────────────────────────────────────────────────────────┘  │
│                            ↓                                     │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ 6. Retry Filter                                           │  │
│  │    - Configured: 3 retries for GET                        │  │
│  │    - Backoff: 50ms → 100ms → 200ms                        │  │
│  │    - Only retry on: BAD_GATEWAY, GATEWAY_TIMEOUT          │  │
│  └───────────────────────────────────────────────────────────┘  │
└───────────────────────────┬─────────────────────────────────────┘
                            │
                            ↓ Forward with trace ID
┌─────────────────────────────────────────────────────────────────┐
│                  MARKET SERVICE (Port 8082)                      │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ Controller receives request                               │  │
│  │ - Headers include: X-B3-TraceId=abc123                    │  │
│  │ - Trace context propagated to logs                        │  │
│  └───────────────────────────────────────────────────────────┘  │
│                            ↓                                     │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ PriceQueryService                                         │  │
│  │ - Query latest_prices table                               │  │
│  │ - Build response DTO                                      │  │
│  └───────────────────────────────────────────────────────────┘  │
│                            ↓                                     │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ Response: 200 OK                                          │  │
│  │ {                                                         │  │
│  │   "scryfallId": "abc123",                                 │  │
│  │   "prices": {...}                                         │  │
│  │ }                                                         │  │
│  └───────────────────────────────────────────────────────────┘  │
└───────────────────────────┬─────────────────────────────────────┘
                            │
                            ↓ Response with trace ID
┌─────────────────────────────────────────────────────────────────┐
│                  GATEWAY (Post-Processing)                       │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ 7. Logging Filter (Response)                              │  │
│  │    - Stop timer: 45ms                                     │  │
│  │    - Log: "Gateway response: GET /api/prices/... ->       │  │
│  │            Status: 200 | Duration: 45ms"                  │  │
│  └───────────────────────────────────────────────────────────┘  │
│                            ↓                                     │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ 8. Circuit Breaker (Update)                               │  │
│  │    - Record success                                       │  │
│  │    - Failure rate: 0%                                     │  │
│  │    - State remains: CLOSED                                │  │
│  └───────────────────────────────────────────────────────────┘  │
└───────────────────────────┬─────────────────────────────────────┘
                            │
                            ↓
┌─────────────────────────────────────────────────────────────────┐
│                     CLIENT RESPONSE                              │
│  Status: 200 OK                                                  │
│  Headers:                                                        │
│    - Access-Control-Allow-Origin: *                              │
│    - X-B3-TraceId: abc123                                        │
│  Body:                                                           │
│    {                                                             │
│      "success": true,                                            │
│      "data": {                                                   │
│        "scryfallId": "abc123",                                   │
│        "prices": {...}                                           │
│      }                                                           │
│    }                                                             │
└─────────────────────────────────────────────────────────────────┘
```

## Circuit Breaker State Machine

```
                    ┌──────────────────┐
                    │                  │
           ┌────────│  CLOSED (Normal) │◄────────┐
           │        │                  │         │
           │        └─────────┬────────┘         │
           │                  │                  │
           │      Failure Rate > 50%             │
           │      (5 of 10 requests)    3 test requests
           │                  │          succeed
           │                  ↓                  │
           │        ┌──────────────────┐         │
           │        │                  │         │
           │        │  OPEN (Failing)  │         │
           │        │                  │         │
           │        └─────────┬────────┘         │
           │                  │                  │
           │          After 60 seconds           │
           │                  │                  │
           │                  ↓                  │
           │        ┌──────────────────┐         │
           │        │                  │         │
           └───────►│  HALF_OPEN       │─────────┘
       If fails     │  (Testing)       │
       go back      │                  │
       to OPEN      └──────────────────┘
```

**States Explained:**

- **CLOSED**: Normal operation. All requests pass through to service.
  - Monitors last 10 requests
  - If >50% fail, transition to OPEN

- **OPEN**: Service is considered down.
  - Return fallback response immediately (no calls to service)
  - Save resources by not calling failing service
  - After 60 seconds, transition to HALF_OPEN

- **HALF_OPEN**: Testing if service recovered.
  - Allow 3 test requests through
  - If all 3 succeed → CLOSED
  - If any fail → OPEN

## Service Mesh Topology

```
                          ┌─────────────────┐
                          │   Zipkin (9411) │
                          │  Trace Viewer   │
                          └────────▲────────┘
                                   │ Trace export
                                   │
┌──────────────────────────────────┼──────────────────────────────┐
│                         Gateway  │  (8080)                       │
│                                  │                               │
│  Routes:                         │                               │
│  • /api/ingestion/**    ────────┼────┐                          │
│  • /api/cards/**        ────────┼────┼────┐                     │
│  • /api/prices/**       ────────┼────┼────┼────┐                │
│                                  │    │    │    │                │
└──────────────────────────────────┼────┼────┼────┼────────────────┘
                                   │    │    │    │
                          Trace IDs│    │    │    │
                          propagate│    │    │    │
                                   ↓    ↓    ↓    ↓
             ┌─────────────────────────────────────────────────┐
             │                                                 │
     ┌───────▼─────────┐  ┌──────────▼──────┐  ┌─────────▼───────┐
     │   Ingestor      │  │    Catalog      │  │     Market      │
     │   (8084)        │  │    (8081)       │  │     (8082)      │
     ├─────────────────┤  ├─────────────────┤  ├─────────────────┤
     │ • Start jobs    │  │ • Card queries  │  │ • Price queries │
     │ • Job status    │  │ • Set queries   │  │ • Admin ops     │
     └─────────┬───────┘  └────────┬────────┘  └────────┬────────┘
               │                   │                     │
               │                   │                     │
               ↓                   ↓                     ↓
     ┌─────────────────┐  ┌─────────────────┐  ┌─────────────────┐
     │ PostgreSQL      │  │ PostgreSQL      │  │ PostgreSQL      │
     │ scrytrack_      │  │ scrytrack_      │  │ scrytrack_      │
     │ ingest          │  │ catalog         │  │ market          │
     └─────────────────┘  └─────────────────┘  └─────────────────┘
```

## Class Diagram

```
┌────────────────────────────────────────────────────────────────┐
│                     GatewayApplication                         │
│                    @SpringBootApplication                      │
└────────────────────────────────────────────────────────────────┘
                            │
        ┌───────────────────┼───────────────────┐
        │                   │                   │
        ↓                   ↓                   ↓
┌──────────────┐   ┌──────────────┐   ┌──────────────┐
│ GatewayConfig│   │WebClientConfig│   │ Controllers  │
│ @Configuration│   │ @Configuration│   │              │
├──────────────┤   ├──────────────┤   ├──────────────┤
│ - Circuit    │   │ - WebClient  │   │ Fallback     │
│   Breaker    │   │   Builder    │   │ Health       │
│ - Time       │   │              │   │              │
│   Limiter    │   │              │   │              │
└──────────────┘   └──────────────┘   └──────────────┘
                            │
                            ↓
                   ┌──────────────┐
                   │    Filters   │
                   ├──────────────┤
                   │ Logging      │
                   │ Filter       │
                   │ Factory      │
                   └──────────────┘
```

## Configuration Layers

```
┌───────────────────────────────────────────────────────────────┐
│                     application.yml                            │
├───────────────────────────────────────────────────────────────┤
│                                                                │
│  1. Spring Cloud Gateway Routes                               │
│     ├── Route Predicates (Path matching)                      │
│     ├── Route Filters (CircuitBreaker, RewritePath)           │
│     └── Default Filters (Retry)                               │
│                                                                │
│  2. CORS Configuration                                         │
│     ├── Allowed Origins: *                                    │
│     ├── Allowed Methods: GET, POST, PUT, DELETE               │
│     └── Max Age: 3600s                                        │
│                                                                │
│  3. Distributed Tracing                                        │
│     ├── Sampling Probability: 100%                            │
│     ├── Baggage Correlation: Enabled                          │
│     └── Zipkin Endpoint: http://localhost:9411                │
│                                                                │
│  4. Actuator Endpoints                                         │
│     ├── health, info, gateway                                 │
│     ├── prometheus, metrics                                   │
│     └── Gateway route inspector                               │
│                                                                │
│  5. SpringDoc OpenAPI                                          │
│     ├── Swagger UI path                                       │
│     └── Service URLs (Ingestor, Catalog, Market)              │
│                                                                │
└───────────────────────────────────────────────────────────────┘
```

## Unified Swagger Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│              Browser: localhost:8080/swagger-ui.html            │
└─────────────────────────┬───────────────────────────────────────┘
                          │
                          ↓
┌─────────────────────────────────────────────────────────────────┐
│                   SpringDoc Swagger UI                           │
│  ┌───────────────────────────────────────────────────────────┐  │
│  │ Dropdown:                                                  │  │
│  │ • Gateway    ─────► /v3/api-docs                          │  │
│  │ • Ingestor   ─────► /ingestor/v3/api-docs ───┐            │  │
│  │ • Catalog    ─────► /catalog/v3/api-docs ────┼────┐       │  │
│  │ • Market     ─────► /market/v3/api-docs ─────┼────┼───┐   │  │
│  └───────────────────────────────────────────────┼────┼───┼───┘  │
└──────────────────────────────────────────────────┼────┼───┼──────┘
                                                   │    │   │
                 Gateway routes rewrite URLs       │    │   │
                                                   ↓    ↓   ↓
              ┌─────────────────────────────────────────────────┐
              │              Gateway Routes                     │
              │  • /ingestor/v3/api-docs/** → localhost:8084   │
              │  • /catalog/v3/api-docs/**  → localhost:8081   │
              │  • /market/v3/api-docs/**   → localhost:8082   │
              └─────────────────────────────────────────────────┘
```

## Failure Handling Flow

```
Client Request
      ↓
┌──────────────────┐
│ Gateway          │
└────────┬─────────┘
         │
         ↓
┌────────────────────────────────────────────────┐
│ Is Circuit Breaker OPEN?                       │
├────────────────────────────────────────────────┤
│ YES → Return Fallback Response immediately     │
│       (Service unavailable, 503)               │
│                                                │
│ NO → Continue to service                       │
└────────┬───────────────────────────────────────┘
         │
         ↓
┌────────────────────────────────────────────────┐
│ Call Service with 3s timeout                   │
├────────────────────────────────────────────────┤
│ SUCCESS → Return response                      │
│                                                │
│ TIMEOUT or 502/504 →                           │
│   ├── Retry #1 (wait 50ms)                     │
│   ├── Retry #2 (wait 100ms)                    │
│   └── Retry #3 (wait 200ms)                    │
│       └── Still failing?                       │
│           ├── Record failure in circuit breaker│
│           └── Return 503 + Fallback Response   │
└────────────────────────────────────────────────┘
```

## Observability Stack

```
┌──────────────────────────────────────────────────────────────┐
│                     Application Logs                          │
│  [urza-gateway,abc123,span1] Gateway request: GET /api/...   │
│  [urza-gateway,abc123,span1] Gateway response: 200 | 45ms    │
└────────────────────────┬─────────────────────────────────────┘
                         │
                         ↓
┌──────────────────────────────────────────────────────────────┐
│                   Prometheus Metrics                          │
│  • gateway_requests_total{route="market-service"}             │
│  • gateway_requests_seconds_bucket{le="0.5"}                  │
│  • resilience4j_circuitbreaker_state{name="marketCB"}         │
└────────────────────────┬─────────────────────────────────────┘
                         │
                         ↓
┌──────────────────────────────────────────────────────────────┐
│                   Zipkin Distributed Traces                   │
│  Trace ID: abc123                                             │
│  ├─ [urza-gateway] GET /api/prices/latest/... (50ms)          │
│  └─ [urza-market] PriceQueryService.getLatestPrices (45ms)    │
└───────────────────────────────────────────────────────────────┘
```

---

**This architecture enables:**
- ✅ Unified API access through single gateway
- ✅ Resilience with circuit breakers and retries
- ✅ End-to-end request tracing
- ✅ Centralized CORS and security
- ✅ Single Swagger UI for all services
- ✅ Production-ready monitoring with Prometheus + Zipkin
