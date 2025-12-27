# Future API Endpoints - TODO List

This document contains API endpoints to add in future iterations of the Urza project.

---

## 🟢 HIGH PRIORITY - Recommended Next

### 1. Collection Management Endpoints (urza-collection service)

**Create Collection Item**
```
POST /api/collection/items
```
**Request Body:**
```json
{
  "printingId": "b0faa7f2-b547-42c4-a810-839da50dadfe",
  "quantity": 1,
  "condition": "near_mint",
  "isFoil": false,
  "purchasePrice": 50000.00,
  "purchaseDate": "2025-12-26",
  "tags": ["legacy", "power-nine"]
}
```
**Why:** Core functionality for actually adding cards to user collections

---

**Get User's Collection**
```
GET /api/collection/items?page=0&size=50&sort=addedAt,desc
```
**Query Params:**
- `setCode` - Filter by set
- `tags` - Filter by tags
- `minValue` / `maxValue` - Price range filter
- `condition` - Filter by card condition

**Why:** View and browse user's collection

---

**Get Collection Statistics**
```
GET /api/collection/stats
```
**Response:**
```json
{
  "totalCards": 1247,
  "uniqueCards": 892,
  "totalValueUsd": 15420.50,
  "valueBySet": {
    "lea": 10000.00,
    "mkm": 245.50
  },
  "mostValuableCard": {
    "printingId": "...",
    "cardName": "Black Lotus",
    "value": 50000.00
  }
}
```
**Why:** Dashboard stats, collection value tracking

---

**Update Collection Item**
```
PATCH /api/collection/items/{id}
```
**Request Body:**
```json
{
  "quantity": 2,
  "condition": "played",
  "tags": ["commander", "trade-binder"]
}
```
**Why:** Update quantity, condition, or tags

---

**Delete Collection Item**
```
DELETE /api/collection/items/{id}
```
**Why:** Remove cards from collection

---

### 2. Quick Validation Endpoints

**Check if Card/Printing Exists**
```
GET /api/cards/printings/{printingId}/exists
```
**Response:**
```json
{
  "exists": true,
  "cardName": "Black Lotus",
  "setCode": "lea",
  "setName": "Limited Edition Alpha"
}
```
**Why:** Validate before adding to collection, better error handling

---

**Validate Bulk Printings**
```
POST /api/cards/printings/validate
```
**Request Body:**
```json
{
  "printingIds": ["uuid1", "uuid2", "uuid3"]
}
```
**Response:**
```json
{
  "valid": ["uuid1", "uuid2"],
  "invalid": ["uuid3"]
}
```
**Why:** Bulk import validation

---

### 3. User Authentication & Management (urza-user service)

**Register User**
```
POST /api/auth/register
```
**Request Body:**
```json
{
  "username": "player1",
  "email": "player1@example.com",
  "password": "securePassword123"
}
```

---

**Login**
```
POST /api/auth/login
```
**Request Body:**
```json
{
  "email": "player1@example.com",
  "password": "securePassword123"
}
```
**Response:**
```json
{
  "token": "jwt-token-here",
  "userId": "uuid",
  "username": "player1"
}
```

---

**Get User Profile**
```
GET /api/users/me
```
**Headers:** `Authorization: Bearer {token}`

---

**Update User Profile**
```
PATCH /api/users/me
```

---

## 🟡 MEDIUM PRIORITY - Quality of Life

### 4. Advanced Card Search

**Search by Advanced Filters**
```
GET /api/cards/advanced-search
```
**Query Params:**
- `colors` - Color identity (e.g., `W,U` for Azorius)
- `colorIdentity` - Exact color identity match
- `types` - Card types (e.g., `Creature,Instant`)
- `supertypes` - Supertypes (e.g., `Legendary`)
- `subtypes` - Subtypes (e.g., `Human,Wizard`)
- `rarity` - Rarity filter (e.g., `RARE,MYTHIC`)
- `minManaValue` / `maxManaValue` - CMC range
- `text` - Oracle text contains
- `format` - Legal in format (e.g., `standard,modern`)

**Example:**
```
/api/cards/advanced-search?colors=U,B&types=Creature&minManaValue=3&maxManaValue=5&format=modern
```
**Why:** Power users, deck building, advanced filtering

---

### 5. Price Filtering & Optimization

**Filter Prices by Type**
```
GET /api/prices/latest/{printingId}?priceTypes=usd,usd_foil
```
**Response:** Only returns requested price types
**Why:** Reduce payload size, faster responses for threshold checks

---

**Get Price Summary**
```
GET /api/prices/summary/{printingId}
```
**Response:**
```json
{
  "printingId": "...",
  "cheapestPrice": {
    "priceType": "usd",
    "price": 1.50
  },
  "averagePrice": 2.35,
  "highestPrice": {
    "priceType": "usd_foil",
    "price": 5.00
  }
}
```
**Why:** Quick price overview without all the details

---

### 6. Recent & Trending Cards

**Recently Added Cards**
```
GET /api/cards/recent?limit=20
```
**Response:** Recently ingested cards (by `createdAt`)
**Why:** Discover new sets, quick "add another" workflow

---

**Price Movers (High Priority)**
```
GET /api/prices/movers?period=7d&direction=gainers&limit=20
```
**Query Params:**
- `period` - `24h`, `7d`, `30d`, `90d`
- `direction` - `gainers` or `losers`
- `limit` - Number of results

**Response:**
```json
{
  "period": "7d",
  "movers": [
    {
      "printingId": "...",
      "cardName": "Cryptic Command",
      "setCode": "mkm",
      "oldPrice": 15.00,
      "newPrice": 25.00,
      "changePercent": 66.67,
      "changeAmount": 10.00
    }
  ]
}
```
**Why:** Market tracking, investment insights, trending cards

---

### 7. Collection Value Tracking

**Get Collection Value History**
```
GET /api/collection/value-history?period=30d
```
**Response:**
```json
{
  "history": [
    {
      "date": "2025-12-01",
      "totalValue": 14800.00
    },
    {
      "date": "2025-12-26",
      "totalValue": 15420.50
    }
  ],
  "changePercent": 4.19
}
```
**Why:** Track collection value over time, ROI tracking

---

### 8. Deck Management

**Create Deck**
```
POST /api/decks
```
**Request Body:**
```json
{
  "name": "Dimir Control",
  "format": "modern",
  "description": "Counter everything",
  "tags": ["competitive", "control"]
}
```

---

**Add Card to Deck**
```
POST /api/decks/{deckId}/cards
```
**Request Body:**
```json
{
  "printingId": "...",
  "quantity": 4,
  "category": "mainboard"  // or "sideboard", "commander"
}
```

---

**Get Deck List**
```
GET /api/decks/{deckId}
```
**Response:** Full deck list with card details, total value, format legality

---

**Get All User Decks**
```
GET /api/decks?page=0&size=20
```

---

## 🔵 LOW PRIORITY - Advanced Features

### 9. Price History & Trends

**Get Price History**
```
GET /api/prices/history/{printingId}?from=2024-01-01&to=2025-12-26
```
**Response:** Historical price data points
**Why:** Price charting, trend analysis

---

**Get Price Trend Analysis**
```
GET /api/prices/trends/{printingId}
```
**Response:**
```json
{
  "printingId": "...",
  "trend": "increasing",
  "volatility": "high",
  "recommendation": "buy",
  "confidence": 0.75,
  "predictedPrice30d": 35.00
}
```
**Why:** Investment analysis, market predictions

---

### 10. Wishlist Management

**Add to Wishlist**
```
POST /api/wishlist/items
```
**Request Body:**
```json
{
  "printingId": "...",
  "targetPrice": 20.00,
  "priority": "high",
  "notes": "Need for EDH deck"
}
```

---

**Get Wishlist**
```
GET /api/wishlist/items
```

---

**Price Alerts**
```
POST /api/wishlist/alerts
```
**Request Body:**
```json
{
  "printingId": "...",
  "condition": "price_below",
  "threshold": 25.00
}
```
**Why:** Price drop notifications, buying opportunities

---

### 11. Trade Management

**Create Trade Offer**
```
POST /api/trades
```
**Request Body:**
```json
{
  "offeringCards": [
    {"printingId": "...", "quantity": 1}
  ],
  "requestingCards": [
    {"printingId": "...", "quantity": 4}
  ],
  "notes": "Willing to add $10 cash"
}
```

---

**Get Trade History**
```
GET /api/trades/history
```

---

### 12. Export & Import

**Export Collection**
```
GET /api/collection/export?format=csv
```
**Formats:** `csv`, `json`, `deckbox`, `moxfield`
**Why:** Backup, portability, integration with other tools

---

**Import Collection**
```
POST /api/collection/import
```
**Request Body:** CSV/JSON file
**Why:** Bulk imports from other platforms

---

### 13. Social & Sharing

**Share Collection**
```
POST /api/collection/share
```
**Response:**
```json
{
  "shareUrl": "https://urza.app/collection/abc123",
  "expiresAt": "2026-01-26T00:00:00Z"
}
```

---

**Get Shared Collection (Public)**
```
GET /api/collection/shared/{shareId}
```
**Why:** Share with friends, trade negotiations

---

### 14. Market Data & Analytics

**Get Market Overview**
```
GET /api/market/overview
```
**Response:**
```json
{
  "totalCards": 850000,
  "averagePrice": 0.35,
  "totalMarketValue": 297500000.00,
  "mostValuableCard": {...},
  "recentSpikes": [...]
}
```

---

**Get Set Price Distribution**
```
GET /api/market/sets/{setCode}/distribution
```
**Response:**
```json
{
  "setCode": "mkm",
  "averagePrice": 1.25,
  "medianPrice": 0.50,
  "priceRanges": {
    "under_1": 200,
    "1_to_5": 50,
    "5_to_10": 20,
    "over_10": 16
  }
}
```

---

### 15. Card Recognition (urza-vision integration)

**Upload Card Image for Recognition**
```
POST /api/vision/identify
```
**Request:** Multipart form with image file
**Response:**
```json
{
  "matches": [
    {
      "printingId": "...",
      "cardName": "Lightning Bolt",
      "setCode": "lea",
      "confidence": 0.95
    }
  ]
}
```
**Why:** Physical collection digitization, mobile app support

---

## 📊 Implementation Priority Summary

| Priority | Category | Estimated Effort | Impact |
|----------|----------|------------------|--------|
| 🟢 High | Collection CRUD | 2-3 days | Essential for MVP |
| 🟢 High | User Auth | 1-2 days | Essential for multi-user |
| 🟢 High | Validation endpoints | 4 hours | Better UX |
| 🟡 Medium | Advanced search | 1 day | Power users |
| 🟡 Medium | Price filtering | 2 hours | Performance |
| 🟡 Medium | Price movers | 4 hours | Market insights |
| 🟡 Medium | Recent cards | 2 hours | Discovery |
| 🟡 Medium | Deck management | 2-3 days | Deck builders |
| 🔵 Low | Price history/trends | 1-2 days | Analytics |
| 🔵 Low | Wishlist | 1 day | Convenience |
| 🔵 Low | Trade management | 2-3 days | Trading community |
| 🔵 Low | Export/Import | 1 day | Data portability |
| 🔵 Low | Social sharing | 1 day | Community |
| 🔵 Low | Market analytics | 2 days | Advanced users |
| 🔵 Low | Vision recognition | 3-4 days | Mobile users |

---

## 🎯 Recommended Implementation Phases

### **Phase 1: User & Collection Management** (Week 1-2)
- User authentication (register, login, JWT)
- Collection CRUD (add, view, update, delete)
- Collection stats
- Basic validation endpoints

### **Phase 2: Discovery & Search** (Week 3)
- Advanced card search
- Recent cards endpoint
- Price movers/gainers

### **Phase 3: Deck Building** (Week 4-5)
- Deck CRUD
- Deck value calculation
- Format legality checking

### **Phase 4: Market Intelligence** (Week 6)
- Price history
- Trend analysis
- Market overview

### **Phase 5: Community Features** (Week 7-8)
- Wishlist & alerts
- Collection sharing
- Trade management

### **Phase 6: Advanced Features** (Week 9+)
- Export/Import
- Vision recognition
- Mobile app integration

---

## 📝 Notes

- All collection endpoints require authentication via JWT
- Rate limiting should be applied to expensive operations (bulk imports, exports)
- Price movers should be cached (updated hourly)
- Vision recognition requires urza-vision service to be running
- Consider pagination for all list endpoints (default: 20 items)
- All endpoints should return proper error codes (400, 401, 403, 404, 500)

---

**Last Updated:** 2025-12-26
**Status:** Ready for implementation planning
