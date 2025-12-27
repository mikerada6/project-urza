# Catalog & Market Service Enhancements - TODO

Simple list of suggested endpoints for urza-catalog and urza-market services.

---

## 📘 CATALOG SERVICE ENHANCEMENTS

### 1. **Quick Card Existence Check**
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

**Why:** Quick validation before fetching images/prices, better error handling in UI

**Effort:** 30 minutes

**Alternative:** Just use existing `GET /api/cards/printings/{printingId}` and handle 404

---

### 2. **Recently Ingested Cards**
```
GET /api/cards/recent?limit=20
```

**Response:**
```json
[
  {
    "printingId": "...",
    "cardName": "Anzrag, the Quake-Mole",
    "setCode": "mkm",
    "setName": "Murders at Karlov Manor",
    "createdAt": "2025-12-25T10:30:00",
    "imageUrl": "/api/images/.../0/normal"
  }
]
```

**Why:**
- Discover newly added sets
- Quick "add another like this" workflow
- Show users what's new

**Effort:** 1 hour

---

### 3. **Advanced Card Search Filters**
```
GET /api/cards/search
```

**Add Query Parameters:**
- `colors` - Color filter (e.g., `W,U` for white/blue)
- `colorIdentity` - Exact color identity
- `types` - Card types (e.g., `Creature,Instant`)
- `subtypes` - Subtypes (e.g., `Human,Wizard`)
- `rarity` - Rarity filter (e.g., `RARE,MYTHIC`)
- `minCmc` / `maxCmc` - Mana value range

**Example:**
```
/api/cards/search?colors=U,B&types=Creature&minCmc=3&maxCmc=5&rarity=RARE
```

**Why:** Advanced filtering for deck builders and power users

**Effort:** 4-6 hours (add filtering logic to CardService)

**Current State:** Basic search by name only exists

---

### 4. **Search Sets by Name**
```
GET /api/sets/search?query=innistrad
```

**Response:**
```json
{
  "content": [
    {
      "code": "mid",
      "name": "Innistrad: Midnight Hunt",
      "releasedAt": "2021-09-24"
    },
    {
      "code": "isd",
      "name": "Innistrad",
      "releasedAt": "2011-09-30"
    }
  ]
}
```

**Why:** Find sets without knowing exact code

**Effort:** 1 hour

**Alternative:** Filter client-side from `GET /api/sets`

---

## 💰 MARKET SERVICE ENHANCEMENTS

### 5. **Filter Prices by Type**
```
GET /api/prices/latest/{printingId}?priceTypes=usd,usd_foil
```

**Current Behavior:** Returns all price types (usd, usd_foil, usd_etched, eur, eur_foil, tix)

**Enhanced Behavior:** Only return requested price types

**Why:**
- Reduce response payload (faster)
- Only fetch USD for threshold check
- Less data over the wire

**Effort:** 1 hour (add query param filtering to PriceController)

---

### 6. **Price Summary (Min/Max/Avg)**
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
  "mostExpensivePrice": {
    "priceType": "usd_foil",
    "price": 5.00
  },
  "averagePrice": 2.35,
  "totalVariants": 3
}
```

**Why:** Quick overview without all price details

**Effort:** 2 hours

---

### 7. **Bulk Price Summary**
```
POST /api/prices/summary/bulk
```

**Request:**
```json
{
  "printingIds": ["uuid1", "uuid2", "uuid3"]
}
```

**Response:**
```json
[
  {
    "printingId": "uuid1",
    "cheapestPrice": 1.50,
    "averagePrice": 2.35
  }
]
```

**Why:** Calculate collection value without fetching full price details for each card

**Effort:** 2 hours

**Alternative:** Use existing `POST /api/prices/latest/bulk` and calculate client-side

---

### 8. **Price Movers - Top Gainers/Losers** ⚠️ Already Exists!
```
GET /api/prices/movers?period=7d&direction=gainers&limit=20
```

**Check if this already exists** - I saw it in the Market controller during exploration

**If missing, add:**
- `period`: `24h`, `7d`, `30d`, `90d`
- `direction`: `gainers` or `losers`
- `priceType`: `usd`, `usd_foil` (optional filter)

**Response:**
```json
{
  "period": "7d",
  "direction": "gainers",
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

**Why:** Market tracking, trending cards, investment insights

**Effort:** 4-6 hours (if doesn't exist)

---

### 9. **Price Change Alerts Configuration** (Future)
```
POST /api/prices/alerts
```

**Request:**
```json
{
  "printingId": "...",
  "priceType": "usd",
  "condition": "price_below",
  "threshold": 20.00
}
```

**Why:** Notify users of price drops/spikes

**Effort:** 1 day (requires background job + notifications)

**Note:** This is more complex, needs Collection/User service integration

---

## 📊 Implementation Priority

| Endpoint | Service | Effort | Impact | Priority |
|----------|---------|--------|--------|----------|
| Filter prices by type | Market | 1 hour | Medium | 🟡 Medium |
| Recently ingested cards | Catalog | 1 hour | Medium | 🟡 Medium |
| Search sets by name | Catalog | 1 hour | Low | 🔵 Low |
| Card existence check | Catalog | 30 min | Low | 🔵 Low |
| Price summary | Market | 2 hours | Medium | 🟡 Medium |
| Bulk price summary | Market | 2 hours | Medium | 🟡 Medium |
| Advanced card filters | Catalog | 4-6 hours | High | 🟢 High |
| Price movers (verify exists) | Market | 0-6 hours | High | 🟢 High |
| Price alerts | Market | 1 day | Low | 🔵 Low |

---

## 🎯 Recommended Order

1. **Check if price movers already exists** (5 min)
2. **Filter prices by type** (1 hour) - Easy win, immediate UX benefit
3. **Advanced card search** (half day) - Power users will love it
4. **Recently ingested cards** (1 hour) - Nice discovery feature
5. **Price summaries** (2-4 hours) - If you need them
6. **Everything else** - As needed

---

## ✅ Already Implemented (You're Good!)

- ✅ Card autocomplete
- ✅ Full card details with oracle text
- ✅ Card search (basic)
- ✅ Card printings
- ✅ Get sets for a card
- ✅ Browse all sets
- ✅ Get set details
- ✅ Set symbols
- ✅ Card images
- ✅ Latest prices
- ✅ Bulk latest prices
- ✅ Price history (check if exists)
- ✅ Trend analysis (check if exists)

---

**Total Catalog Enhancements:** 4 endpoints (~7 hours)
**Total Market Enhancements:** 5 endpoints (~10 hours)
**Grand Total:** 9 endpoints (~17 hours / 2 days)

Most are optional quality-of-life improvements. You have everything essential for your Angular POC! 🚀
