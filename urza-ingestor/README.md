# Urza Ingestor (Mishra)

The firehose service for ingesting Scryfall bulk data files.

## Purpose

Processes large Scryfall bulk JSON files and broadcasts card data to RabbitMQ for consumption by downstream services.

## Capabilities

- **File-based ingestion**: Load JSON files from local filesystem
- **Streaming parser**: Handles multi-GB files without loading into memory
- **Job tracking**: Persistent job history with progress tracking
- **RabbitMQ broadcasting**: Publishes raw cards, prices, and image URLs

## API Endpoints

### Start Ingestion

```bash
POST /api/ingestion/start
Content-Type: application/json

{
  "filePath": "/path/to/scryfall-default-cards-20220101.json"
}
```

Returns:
```json
{
  "success": true,
  "data": {
    "jobId": "550e8400-e29b-41d4-a716-446655440000",
    "message": "Ingestion job started"
  },
  "timestamp": "2025-01-15T10:30:00"
}
```

### Check Job Status

```bash
GET /api/ingestion/status/{jobId}
```

### List Recent Jobs

```bash
GET /api/ingestion/jobs/recent
```

### List Jobs by Status

```bash
GET /api/ingestion/jobs?status=RUNNING
```

### Cancel Job

```bash
POST /api/ingestion/cancel/{jobId}
```

## Messages Published

### 1. Raw Card Data
- **Exchange**: `urza.ingest.exchange`
- **Routing Key**: `raw.card.found`
- **Consumer**: Catalog (for deduplication)

### 2. Price Updates
- **Exchange**: `urza.ingest.exchange`
- **Routing Key**: `price.update`
- **Consumers**: Market (history), Collection (valuation cache)

### 3. Image URLs
- **Exchange**: `urza.image.exchange`
- **Routing Key**: `image.found`
- **Consumer**: Catalog (for download)

## Database

Uses `scrytrack_ingest` database to track:
- Job history
- Processing statistics
- Failure logs

## Configuration

See `application.yml` for configuration options including:
- Database connection
- RabbitMQ connection
- Scryfall API settings
- Job batch sizes

## Running Locally

```bash
# Start dependencies
docker-compose up -d postgres rabbitmq

# Run the service
./mvnw spring-boot:run -pl urza-ingestor

# Trigger ingestion
curl -X POST http://localhost:8084/api/ingestion/start \
  -H "Content-Type: application/json" \
  -d '{"filePath": "/data/scryfall-cards.json"}'
```
