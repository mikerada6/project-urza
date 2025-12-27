@echo off
REM ============================================
REM Project Urza - Git History Reset Script
REM ============================================
REM This script will:
REM 1. Remove all git history
REM 2. Create a fresh repository
REM 3. Add all files (respecting .gitignore)
REM 4. Make a clean initial commit
REM ============================================

echo.
echo ============================================
echo Project Urza - Git History Reset
echo ============================================
echo.
echo WARNING: This will DELETE all git history!
echo.
pause

REM Step 1: Remove .git directory (backup first)
echo.
echo [1/5] Backing up current .git directory...
if exist .git.backup (
    echo Removing old backup...
    rmdir /s /q .git.backup
)
move .git .git.backup
echo Git history backed up to .git.backup

REM Step 2: Initialize new repository
echo.
echo [2/5] Initializing new git repository...
git init
echo Repository initialized

REM Step 3: Set initial branch to master (or main if you prefer)
echo.
echo [3/5] Setting branch name to master...
git branch -M master

REM Step 4: Add all files (respecting .gitignore)
echo.
echo [4/5] Adding all files (respecting .gitignore)...
git add .
echo Files staged

REM Step 5: Create initial commit
echo.
echo [5/5] Creating initial commit...
git commit -m "Initial commit - Project Urza ERP System

Project Urza is an event-driven microservices ERP system for managing
Magic: The Gathering card assets with comprehensive market tracking.

Architecture:
- Event-Driven Microservices (Spring Boot 3.2.1)
- Database-per-Service pattern (PostgreSQL 16)
- RabbitMQ for async messaging
- Spring Cloud Gateway for API routing

Services:
- urza-ingestor: Scryfall data ingestion and streaming
- urza-catalog: Card definitions, printings, and images (source of truth)
- urza-market: Price tracking with monthly partitioned tables
- urza-collection: User inventory and deck management
- urza-gateway: API gateway with JWT authentication
- urza-user: User management and authentication
- urza-common: Shared DTOs, enums, and utilities

Observability:
- Prometheus + Grafana for metrics
- Zipkin for distributed tracing
- Loki for centralized logging
- Micrometer instrumentation throughout

Key Features:
- Hash-based deduplication for cards and printings
- Batch processing for high-volume ingestion (2,500+ msg/sec)
- Content hash recalculation API for schema changes
- Configurable logging verbosity for bulk operations

Tech Stack:
- Java 17, Spring Boot 3.2.1, Spring Cloud 2023.0.0
- PostgreSQL 16 with Flyway migrations
- RabbitMQ (AMQP), Maven build system
- Docker for infrastructure services

🤖 Generated with Claude Code (https://claude.com/claude-code)

Co-Authored-By: Claude Sonnet 4.5 <noreply@anthropic.com>"

echo.
echo ============================================
echo Git history reset complete!
echo ============================================
echo.
echo Next steps:
echo 1. Review the commit: git log
echo 2. Add remote: git remote add origin [URL]
echo 3. Push: git push -u origin master --force
echo.
echo Old git history is backed up in .git.backup
echo You can delete it when you're sure everything is correct
echo.
pause
