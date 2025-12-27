# Price History API Endpoints

## Priority 1: Price History (✅ IMPLEMENTED)

### 1. Get Price History for a Card

```http
GET /api/prices/history/{scryfallId}
```

**Query Parameters:**
- `priceType` (optional, default: "usd") - Price type to query
  - Valid values: `usd`, `usd_foil`, `usd_etched`, `eur`, `eur_foil`, `tix`
- `startDate` (optional) - Start date in `YYYY-MM-DD` format
- `endDate` (optional) - End date in `YYYY-MM-DD` format

**Example Requests:**
```bash
# Get all USD price history for a card
curl http://localhost:8082/api/prices/history/abc-123-def-456

# Get EUR foil prices for the last 30 days
curl "http://localhost:8082/api/prices/history/abc-123-def-456?priceType=eur_foil&startDate=2025-11-25&endDate=2025-12-25"
```

**Response:**
```json
{
  "success": true,
  "data": [
    {
      "scryfallId": "abc-123-def-456",
      "priceType": "usd",
      "price": 12.50,
      "priceDate": "2025-12-25T10:00:00",
      "priceChange": 0.50,
      "priceChangePct": 4.17
    },
    {
      "scryfallId": "abc-123-def-456",
      "priceType": "usd",
      "price": 12.00,
      "priceDate": "2025-12-24T10:00:00",
      "priceChange": -0.25,
      "priceChangePct": -2.04
    }
  ],
  "error": null
}
```

### 2. Get Price History for Charting

```http
GET /api/prices/history/{scryfallId}/chart
```

**Query Parameters:**
- `startDate` (optional, default: 90 days ago) - Start date in `YYYY-MM-DD` format
- `endDate` (optional, default: today) - End date in `YYYY-MM-DD` format

**Example Request:**
```bash
# Get chart data for last 90 days (default)
curl http://localhost:8082/api/prices/history/abc-123-def-456/chart

# Get chart data for specific date range
curl "http://localhost:8082/api/prices/history/abc-123-def-456/chart?startDate=2025-01-01&endDate=2025-12-25"
```

**Response:**
```json
{
  "success": true,
  "data": {
    "scryfallId": "abc-123-def-456",
    "cardName": "Black Lotus",
    "startDate": "2025-10-01",
    "endDate": "2025-12-25",
    "dataPoints": [
      {
        "date": "2025-12-25",
        "usd": 12.50,
        "usdFoil": 25.00,
        "eur": 11.80,
        "eurFoil": 23.50,
        "tix": 8.00
      },
      {
        "date": "2025-12-24",
        "usd": 12.00,
        "usdFoil": 24.50,
        "eur": 11.50,
        "eurFoil": null,
        "tix": 7.80
      }
    ]
  },
  "error": null
}
```

**Features:**
- Returns all price types (usd, usd_foil, eur, eur_foil, tix) per day
- Optimized for charting libraries (Chart.js, Recharts, etc.)
- Null values for price types with no data on that day
- Includes card name from registry for display
- Data points sorted chronologically

## Swagger/OpenAPI Documentation

Access interactive API documentation at:
```
http://localhost:8082/swagger-ui.html
```

## Performance Notes

- Price history queries use indexed columns: `(scryfall_id, price_type, price_date)`
- Monthly partitioning optimizes queries on large datasets (2022-2026)
- Date range queries benefit from partition pruning
- Chart endpoint aggregates data by day for efficient charting

## Priority 2: Current Price Endpoints (✅ IMPLEMENTED)

### 3. Get Latest Prices for a Card

```http
GET /api/prices/latest/{scryfallId}
```

**Example Request:**
```bash
curl http://localhost:8082/api/prices/latest/abc-123-def-456
```

**Response:**
```json
{
  "success": true,
  "data": {
    "scryfallId": "abc-123-def-456",
    "cardName": "Black Lotus",
    "lastUpdated": "2025-12-25T10:30:00",
    "prices": {
      "usd": {
        "price": 12.50,
        "previousPrice": 12.00,
        "priceChange": 0.50,
        "priceChangePct": 4.17,
        "priceDate": "2025-12-25T10:00:00"
      },
      "usd_foil": {
        "price": 25.00,
        "previousPrice": 24.00,
        "priceChange": 1.00,
        "priceChangePct": 4.17,
        "priceDate": "2025-12-25T10:00:00"
      },
      "eur": {
        "price": 11.80,
        "previousPrice": 11.50,
        "priceChange": 0.30,
        "priceChangePct": 2.61,
        "priceDate": "2025-12-25T10:00:00"
      }
    }
  },
  "error": null
}
```

**Features:**
- Returns all available price types for the card
- Includes price change from previous update
- Shows percentage change for quick market assessment
- Card name included for display purposes

### 4. Get Latest Prices for Multiple Cards (Bulk)

```http
POST /api/prices/latest/bulk
```

**Request Body:**
```json
{
  "scryfallIds": [
    "abc-123-def-456",
    "def-456-ghi-789",
    "ghi-789-jkl-012"
  ]
}
```

**Constraints:**
- Maximum 100 cards per request
- Request body is validated

**Example Request:**
```bash
curl -X POST http://localhost:8082/api/prices/latest/bulk \
  -H "Content-Type: application/json" \
  -d '{
    "scryfallIds": [
      "abc-123-def-456",
      "def-456-ghi-789"
    ]
  }'
```

**Response:**
```json
{
  "success": true,
  "data": [
    {
      "scryfallId": "abc-123-def-456",
      "cardName": "Black Lotus",
      "lastUpdated": "2025-12-25T10:30:00",
      "prices": {
        "usd": {
          "price": 12.50,
          "previousPrice": 12.00,
          "priceChange": 0.50,
          "priceChangePct": 4.17,
          "priceDate": "2025-12-25T10:00:00"
        }
      }
    },
    {
      "scryfallId": "def-456-ghi-789",
      "cardName": "Mox Pearl",
      "lastUpdated": "2025-12-25T10:30:00",
      "prices": {
        "usd": {
          "price": 8.50,
          "previousPrice": 8.25,
          "priceChange": 0.25,
          "priceChangePct": 3.03,
          "priceDate": "2025-12-25T10:00:00"
        }
      }
    }
  ],
  "error": null
}
```

**Use Cases:**
- Display prices for deck lists (60-100 cards)
- Portfolio valuation
- Bulk price checks for inventory management
- Collection value calculation

**Performance:**
- Single database query for all cards
- Optimized for batch operations
- Results maintain input order

## Priority 3: Market Analysis Endpoints (✅ IMPLEMENTED)

### 5. Get Market Movers (Top Gainers/Losers)

```http
GET /api/prices/movers
```

**Query Parameters:**
- `period` (optional, default: "7d") - Time period: `24h`, `7d`, `30d`, `90d`
- `direction` (optional, default: "gainers") - Direction: `gainers` or `losers`
- `priceType` (optional, default: "usd") - Price type to analyze
- `limit` (optional, default: 20) - Maximum results to return

**Example Requests:**
```bash
# Top 20 gainers (default)
curl "http://localhost:8082/api/prices/movers"

# Top 10 USD foil losers
curl "http://localhost:8082/api/prices/movers?direction=losers&priceType=usd_foil&limit=10"

# Top 50 EUR gainers
curl "http://localhost:8082/api/prices/movers?direction=gainers&priceType=eur&limit=50"
```

**Response:**
```json
{
  "success": true,
  "data": {
    "period": "7d",
    "direction": "gainers",
    "totalResults": 20,
    "cards": [
      {
        "scryfallId": "abc-123",
        "cardName": "Lightning Bolt",
        "priceType": "usd",
        "currentPrice": 5.50,
        "previousPrice": 4.00,
        "priceChange": 1.50,
        "priceChangePct": 37.50,
        "priceDate": "2025-12-25T10:00:00"
      },
      {
        "scryfallId": "def-456",
        "cardName": "Dark Ritual",
        "priceType": "usd",
        "currentPrice": 3.25,
        "previousPrice": 2.50,
        "priceChange": 0.75,
        "priceChangePct": 30.00,
        "priceDate": "2025-12-25T10:00:00"
      }
    ]
  }
}
```

**Use Cases:**
- Identify trending cards for speculation
- Market monitoring and alerts
- Detect price spikes (buyouts, new combos discovered)
- Find undervalued cards (for losers)

### 6. Get Price Trend Analysis

```http
GET /api/prices/trends/{scryfallId}
```

**Query Parameters:**
- `period` (optional, default: "30d") - Analysis period: `7d`, `30d`, `90d`, `1y`
- `priceType` (optional, default: "usd") - Price type to analyze

**Example Requests:**
```bash
# 30-day trend analysis (default)
curl "http://localhost:8082/api/prices/trends/abc-123-def-456"

# 90-day EUR foil trend
curl "http://localhost:8082/api/prices/trends/abc-123-def-456?period=90d&priceType=eur_foil"
```

**Response:**
```json
{
  "success": true,
  "data": {
    "scryfallId": "abc-123-def-456",
    "cardName": "Black Lotus",
    "priceType": "usd",
    "period": "30d",
    "startDate": "2025-11-25",
    "endDate": "2025-12-25",
    "currentPrice": 12.50,
    "averagePrice": 11.80,
    "medianPrice": 11.75,
    "highPrice": 13.00,
    "lowPrice": 10.50,
    "highPriceDate": "2025-12-15",
    "lowPriceDate": "2025-11-28",
    "priceChange": 2.00,
    "priceChangePct": 19.05,
    "volatility": 8.50,
    "trend": "RISING",
    "dataPoints": 62
  }
}
```

**Trend Values:**
- `RISING` - Price increased > 5% over period
- `FALLING` - Price decreased > 5% over period
- `STABLE` - Price change within ±5%
- `NO_DATA` - No price history available

**Metrics Explained:**
- **averagePrice** - Mean price over the period
- **medianPrice** - Middle value (50th percentile)
- **volatility** - Standard deviation as % of average (higher = more volatile)
- **priceChangePct** - Total % change from start to end of period
- **dataPoints** - Number of price records analyzed

**Use Cases:**
- Investment analysis (is this card trending up?)
- Risk assessment (high volatility = risky)
- Optimal buy/sell timing (near high/low prices)
- Portfolio performance tracking

## Coming Soon (Priority 4)

### Priority 4: Search Endpoints
- `GET /api/prices/search` - Find cards by price criteria (price range, set, rarity filters)
