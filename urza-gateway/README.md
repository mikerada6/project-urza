# Urza Gateway Service

**API Gateway for Project Urza microservices**

Port: **8080**

## Quick Start

```bash
# Start all services first
mvn spring-boot:run -pl urza-ingestor   # Port 8084
mvn spring-boot:run -pl urza-catalog    # Port 8081
mvn spring-boot:run -pl urza-market     # Port 8082

# Then start Gateway
mvn spring-boot:run -pl urza-gateway    # Port 8080
```

## Unified Swagger UI

**Access all API documentation in one place:**

```
http://localhost:8080/swagger-ui.html
```

Use the dropdown in the top-right to switch between services:
- **Gateway** - Health checks and fallback endpoints
- **Ingestor** - Bulk data ingestion
- **Catalog** - Card catalog queries
- **Market** - Price data and analytics

## Quick Tests

**Health check all services:**
```bash
curl http://localhost:8080/health/services
```

**Get latest price (Market service):**
```bash
curl http://localhost:8080/api/prices/latest/{scryfallId}
```

**Search cards (Catalog service):**
```bash
curl http://localhost:8080/api/cards/search?name=Lightning+Bolt
```

**Start ingestion (Ingestor service):**
```bash
curl -X POST http://localhost:8080/api/ingestion/start \
  -H "Content-Type: application/json" \
  -d '{"filePath": "/path/to/data.json"}'
```

## Routes

| Path Pattern | Service | Port |
|--------------|---------|------|
| `/api/ingestion/**` | Ingestor | 8084 |
| `/api/cards/**`, `/api/sets/**`, `/api/images/**`, `/api/symbols/**` | Catalog | 8081 |
| `/api/prices/**`, `/api/admin/**` | Market | 8082 |

## Features

✅ **Single Entry Point** - Call `localhost:8080` for all services
✅ **Circuit Breaker** - Automatic fallback when services are down
✅ **Retry Logic** - 3 retries with exponential backoff for GET requests
✅ **CORS** - Enabled for browser-based clients
✅ **Distributed Tracing** - Zipkin integration with trace ID propagation
✅ **Request Logging** - Timing and status for every request
✅ **Unified Swagger** - All endpoints in one UI

## Monitoring

**Gateway metrics:**
```bash
curl http://localhost:8080/actuator/prometheus
```

**Active routes:**
```bash
curl http://localhost:8080/actuator/gateway/routes
```

**Distributed traces:**
```
http://localhost:9411  # Zipkin UI
```

## Documentation

See [GATEWAY_GUIDE.md](GATEWAY_GUIDE.md) for complete documentation including:
- What is an API Gateway?
- Architecture overview
- Testing strategies
- Production considerations
- Troubleshooting guide

## Technology Stack

- **Spring Cloud Gateway** - Reactive API Gateway
- **Resilience4j** - Circuit breaker and retry
- **Micrometer Tracing** - Distributed tracing with Zipkin
- **Spring WebFlux** - Non-blocking, reactive runtime
- **SpringDoc OpenAPI** - Unified Swagger documentation
