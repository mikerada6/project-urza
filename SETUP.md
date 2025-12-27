# Project Urza - Local Setup Guide

This guide explains how to configure your local development environment for Project Urza.

## Prerequisites

- Java 17 or later
- Maven 3.8+
- Access to infrastructure services (PostgreSQL, RabbitMQ, Zipkin) on Unraid server or local setup

## Configuration Setup

All configuration is managed through a single `.env` file in the project root.

### Step 1: Create Your .env File

Copy the example file and update with your actual values:

```bash
cp .env.example .env
```

### Step 2: Edit .env File

Open `.env` and update the values for your environment:

```bash
# Database - Update hostname and password
DB_URL=jdbc:postgresql://YOUR_DB_HOST:5432/scrytrack_catalog?stringtype=unspecified
DB_USERNAME=scrytrack-dev
DB_PASSWORD=your-actual-password

# RabbitMQ - Update hostname if needed
RABBITMQ_HOST=your-rabbitmq-host
RABBITMQ_PORT=5672
RABBITMQ_USERNAME=guest
RABBITMQ_PASSWORD=guest

# Zipkin - Update hostname if needed
ZIPKIN_ENDPOINT=http://your-zipkin-host:9411/api/v2/spans

# Catalog Service - Image storage paths (Windows or Linux)
IMAGES_STORAGE_PATH=D:/magic/images
SET_SYMBOLS_STORAGE_PATH=D:/magic/set-symbols
```

### Step 3: Update Database Name for Different Services

When running different services, update the database name in `DB_URL`:

- **Ingestor**: `scrytrack_ingest`
- **Catalog**: `scrytrack_catalog`
- **Market**: `scrytrack_market`
- **Collection**: `scrytrack_collection`

Example for running the Market service:
```bash
DB_URL=jdbc:postgresql://192.168.86.250:5432/scrytrack_market
```

## Running Services

### Build All Modules
```bash
mvn clean install
```

### Run Individual Services

Spring Boot automatically loads the `.env` file from the project root:

```bash
# Ingestor (port 8084)
mvn spring-boot:run -pl urza-ingestor

# Catalog (port 8081)
mvn spring-boot:run -pl urza-catalog

# Market (port 8082)
mvn spring-boot:run -pl urza-market

# Collection (port 8083)
mvn spring-boot:run -pl urza-collection

# Gateway (port 8080)
mvn spring-boot:run -pl urza-gateway
```

## Important Notes

- **Never commit `.env`** - This file contains credentials and is in `.gitignore`
- **`.env.example` is safe to commit** - It contains only placeholder values
- **One .env for all services** - No need to juggle different environment variables across projects
- **Database initialization** - Flyway migrations run automatically on service startup
- **Infrastructure dependencies** - Ensure PostgreSQL, RabbitMQ, and Zipkin are accessible before starting services

## Verification

After starting a service, verify it's running:

```bash
# Check health endpoint (replace port with service port)
curl http://localhost:8081/actuator/health

# Check Prometheus metrics
curl http://localhost:8081/actuator/prometheus

# View Swagger UI (example: Catalog service)
# Open browser: http://localhost:8081/swagger-ui.html
```

## Troubleshooting

### Connection Refused Errors
- Verify infrastructure services (PostgreSQL, RabbitMQ, Zipkin) are running
- Check `.env` has correct hostnames and ports
- Ensure firewall rules allow connections

### Database Migration Errors
- Check database user has necessary permissions
- Verify database exists and is accessible
- Review Flyway migration logs in console output
- Ensure `DB_URL` points to the correct database for the service

### RabbitMQ Connection Issues
- Verify RabbitMQ management UI is accessible: `http://YOUR_RABBITMQ_HOST:15672`
- Check credentials in `.env` are correct
- Ensure virtual host exists (default is `/`)

### .env File Not Loading
- Ensure `.env` is in the project root directory (same level as `pom.xml`)
- Spring Boot 2.4+ automatically loads `.env` files
- Check for syntax errors in `.env` (no spaces around `=`)
- Verify file is named exactly `.env` (not `.env.txt`)

## Next Steps

See [CLAUDE.md](CLAUDE.md) for detailed architecture documentation and development guidelines.
