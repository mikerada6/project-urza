# Angular SPA - Collection Import Tool
## Requirements Document

---

## 🎯 Project Overview

A single-page Angular application that allows users to quickly and easily import their Magic: The Gathering card collection. The tool provides an intuitive workflow for searching cards, selecting specific printings, and tracking valuable cards.

**Target Users:** Magic: The Gathering players digitizing their physical card collections

**Core Goal:** Make collection import fast, accurate, and enjoyable

---

## 📋 User Workflow

### Step-by-Step Process

```
1. Type card name
   ↓ (autocomplete suggestions appear)
2. Select card from suggestions
   ↓ (dropdown of sets appears)
3. Select set from dropdown
   ↓ (list of printings appears)
4. Hover over collector number
   ↓ (card image preview shows)
5. Select finish (foil/non-foil) and quantity
   ↓
6. Click "Add to Collection"
   ↓ (if valuable)
7. Cash register sound plays + visual alert
```

---

## 🖥️ UI Requirements

### Component 1: Card Search Input

**Location:** Top of page

**Functionality:**
- Text input with autocomplete
- As user types, show dropdown of matching card names
- Minimum 2 characters before searching
- Debounce requests (300ms)
- Show loading indicator while searching
- Display up to 10 suggestions
- Clear button to reset search

**API Endpoint:**
```
GET /api/cards/autocomplete?query={userInput}&limit=10
```

**Suggestion Display:**
```
┌─────────────────────────────────────┐
│ Search for a card...                │
│ ┌─────────────────────────────────┐ │
│ │ black lo_                       │ │
│ └─────────────────────────────────┘ │
│                                     │
│ Suggestions:                        │
│ • Black Lotus                       │
│ • Black Lotus (Alpha)               │
│ • Blackcleave Cliffs                │
│ • Blacksmith's Skill                │
└─────────────────────────────────────┘
```

---

### Component 2: Set Selector Dropdown

**Location:** Below search input (appears after card selection)

**Functionality:**
- Dropdown showing all sets this card was printed in
- Each option displays:
  - **Set symbol** (SVG icon)
  - **Set code** (e.g., "LEA")
  - **Set name** (e.g., "Limited Edition Alpha")
  - **Printing count** (e.g., "1 printing")
- Ordered by release date (newest first)
- Set symbol loaded from `/api/sets/{setCode}/symbol`

**API Endpoint:**
```
GET /api/cards/{oracleId}/sets
```

**Visual Design:**
```
┌──────────────────────────────────────────────┐
│ Select a set:                                │
│                                              │
│ ┌──────────────────────────────────────────┐ │
│ │ [LEA symbol] LEA - Limited Edition Alpha │ │
│ │              (1 printing)                │ │
│ ├──────────────────────────────────────────┤ │
│ │ [2ED symbol] 2ED - Unlimited Edition     │ │
│ │              (1 printing)                │ │
│ ├──────────────────────────────────────────┤ │
│ │ [VMA symbol] VMA - Vintage Masters       │ │
│ │              (1 printing)                │ │
│ └──────────────────────────────────────────┘ │
└──────────────────────────────────────────────┘
```

---

### Component 3: Printing Selector

**Location:** Below set selector (appears after set selection)

**Functionality:**
- Display list/grid of all printings in selected set
- Show collector number for each printing
- Hover over collector number → show card image preview
- Image preview should:
  - Appear next to cursor or in fixed sidebar
  - Load from `/api/images/{printingId}/0/normal`
  - Show loading spinner while fetching
  - Cache loaded images
- Display other printing details:
  - Collector number (e.g., "#232")
  - Rarity (with icon/color)
  - Available finishes (Foil, Non-foil)
- Clicking a printing selects it for adding

**API Endpoint:**
```
GET /api/cards/{oracleId}/printings
Filter by setCode client-side
```

**Visual Design:**
```
┌────────────────────────────────────────────┐
│ Printings in Limited Edition Alpha:        │
│                                            │
│ ┌──────┬─────────┬─────────────────────┐  │
│ │ #232 │ [Rare]  │ Foil, Non-foil      │  │
│ └──────┴─────────┴─────────────────────┘  │
│   ↑ Hover to preview image                │
│                                            │
│ [Card Image Preview]                       │
│ ┌─────────────┐                           │
│ │             │                           │
│ │   Black     │                           │
│ │   Lotus     │                           │
│ │             │                           │
│ └─────────────┘                           │
└────────────────────────────────────────────┘
```

---

### Component 4: Finish & Quantity Selector

**Location:** Below printing selector (appears after printing selection)

**Functionality:**
- Radio buttons or toggle for finish selection:
  - Non-foil
  - Foil (only if available for this printing)
  - Etched (if available)
- Number input for quantity
  - Default: 1
  - Min: 1
  - Max: 999
  - Increment/decrement buttons
- Display selected card summary:
  - Card name
  - Set name
  - Collector number
  - Finish
- "Add to Collection" button

**Visual Design:**
```
┌────────────────────────────────────────────┐
│ Add to Collection                          │
│                                            │
│ Card: Black Lotus                          │
│ Set: Limited Edition Alpha (LEA)           │
│ Collector #: 232                           │
│                                            │
│ Finish:                                    │
│ ○ Non-foil  ○ Foil                        │
│                                            │
│ Quantity:                                  │
│ [-] [  4  ] [+]                           │
│                                            │
│ ┌──────────────────────────┐              │
│ │  Add to Collection       │              │
│ └──────────────────────────┘              │
└────────────────────────────────────────────┘
```

---

### Component 5: Value Alert System

**Location:** Modal/Toast notification

**Functionality:**
- When user clicks "Add to Collection":
  1. Fetch latest price for selected printing
  2. Check if price > threshold (default: $50 USD)
  3. If valuable:
     - Play cash register sound (`assets/sounds/cash-register.mp3`)
     - Show visual alert (modal, toast, or banner)
     - Display card value
     - Suggest setting aside for special collection
  4. Add card to temporary collection list
  5. Reset form for next entry

**API Endpoint:**
```
GET /api/prices/latest/{printingId}
```

**Price Check Logic:**
```typescript
const VALUABLE_THRESHOLD = 50.00; // $50 USD

// Get price for selected finish
const priceType = selectedFinish === 'FOIL' ? 'usd_foil' : 'usd';
const priceInfo = latestPrice.prices.find(p => p.priceType === priceType);

if (priceInfo && priceInfo.price > VALUABLE_THRESHOLD) {
  playSound('cash-register');
  showAlert({
    title: '💰 High Value Card Detected!',
    message: `This card is worth $${priceInfo.price.toFixed(2)}`,
    suggestion: 'Consider setting aside for special storage or sale'
  });
}
```

**Visual Design - Alert Modal:**
```
┌────────────────────────────────────────────┐
│ 💰 High Value Card Detected!               │
│                                            │
│ Black Lotus (LEA #232)                     │
│                                            │
│ Current Value: $50,000.00                  │
│                                            │
│ ⚠️  Consider:                              │
│ • Special storage (safe, binder)           │
│ • Professional grading                     │
│ • Insurance documentation                  │
│ • Selling to maximize value                │
│                                            │
│ ┌──────────┐  ┌──────────────────┐        │
│ │ Got It   │  │ Mark as Special  │        │
│ └──────────┘  └──────────────────┘        │
└────────────────────────────────────────────┘
```

---

### Component 6: Collection Preview (Optional)

**Location:** Right sidebar or bottom panel

**Functionality:**
- Show cards added in current session
- Display:
  - Card name
  - Set code
  - Quantity
  - Total value
- "Start Over" button to clear
- "Save Collection" button (for future Collection service integration)

**Visual Design:**
```
┌────────────────────────────────┐
│ Session Summary                │
│                                │
│ Cards Added: 15                │
│ Total Value: $125.50           │
│                                │
│ • Black Lotus (LEA) x1         │
│   $50,000.00                   │
│                                │
│ • Lightning Bolt (LEA) x4      │
│   $12.00                       │
│                                │
│ • Island (LEA) x10             │
│   $5.50                        │
│                                │
│ ┌──────────────────────────┐  │
│ │ Clear Session            │  │
│ └──────────────────────────┘  │
└────────────────────────────────┘
```

---

## 🔧 Technical Requirements

### Frontend Stack
- **Framework:** Angular 17+
- **UI Library:** Angular Material or PrimeNG (recommended)
- **HTTP Client:** Angular HttpClient
- **State Management:** Angular Services (or NgRx for complex state)
- **Styling:** SCSS/SASS

### API Integration

**Base URL:** `http://localhost:8080` (Gateway)

**Required Endpoints:**
```typescript
// Card Search
GET /api/cards/autocomplete?query={text}&limit=10

// Get Sets for Card
GET /api/cards/{oracleId}/sets

// Get Printings
GET /api/cards/{oracleId}/printings

// Get Card Image
GET /api/images/{printingId}/0/normal

// Get Latest Price
GET /api/prices/latest/{printingId}

// Get Set Symbol
GET /api/sets/{setCode}/symbol
```

### Services Architecture

```typescript
// catalog.service.ts
@Injectable({ providedIn: 'root' })
export class CatalogService {
  autocomplete(query: string, limit: number): Observable<CardSuggestion[]>
  getSetsForCard(oracleId: string): Observable<SetSummary[]>
  getCardPrintings(oracleId: string): Observable<CardPrinting[]>
  getCardImage(printingId: string): string // Returns URL
}

// market.service.ts
@Injectable({ providedIn: 'root' })
export class MarketService {
  getLatestPrice(printingId: string): Observable<PriceData>
}

// collection-import.service.ts
@Injectable({ providedIn: 'root' })
export class CollectionImportService {
  private collection: CollectionItem[] = []

  addCard(item: CollectionItem): void
  getCollection(): CollectionItem[]
  clearCollection(): void
  getTotalValue(): number
}

// audio.service.ts
@Injectable({ providedIn: 'root' })
export class AudioService {
  playSound(soundName: string): void
}
```

### Data Models

```typescript
interface CardSuggestion {
  oracleId: string;
  name: string;
}

interface SetSummary {
  setCode: string;
  setName: string;
  symbolUrl: string;
  printingCount: number;
}

interface CardPrinting {
  printingId: string;
  oracleId: string;
  cardName: string;
  setCode: string;
  setName: string;
  collectorNumber: string;
  rarity: string;
  finishes: string[]; // ['FOIL', 'NONFOIL']
}

interface PriceData {
  printingId: string;
  cardName: string;
  setCode: string;
  prices: PriceInfo[];
}

interface PriceInfo {
  priceType: string; // 'usd', 'usd_foil', etc.
  price: number;
  previousPrice?: number;
  priceChangePct?: number;
}

interface CollectionItem {
  printingId: string;
  cardName: string;
  setCode: string;
  collectorNumber: string;
  finish: string;
  quantity: number;
  price?: number;
  addedAt: Date;
}
```

---

## 🎨 UX Requirements

### Performance
- Autocomplete debounced (300ms)
- Image lazy loading
- Cache loaded images
- Show loading states for all async operations
- Optimistic UI updates

### Accessibility
- Keyboard navigation support
- ARIA labels on all interactive elements
- Focus management
- Screen reader friendly

### Responsive Design
- Mobile-first approach
- Desktop: Side-by-side layout
- Mobile: Stacked vertical layout
- Touch-friendly targets (min 44px)

### Error Handling
- Network errors: Show retry button
- 404 errors: Clear, helpful messages
- Validation errors: Inline feedback
- Timeout handling: Retry mechanism

---

## 🔊 Audio Requirements

### Cash Register Sound
- **File:** `/assets/sounds/cash-register.mp3`
- **Trigger:** Card value > $50 USD
- **Volume:** Moderate (70%)
- **Duration:** Short (~2 seconds)
- **Fallback:** Silent if audio fails to load
- **User Control:** Mute option in settings (future)

**Sound Effect Requirements:**
- Clear, pleasant tone
- Not annoying on repeat
- Professional quality
- Format: MP3, AAC, or WAV

---

## 💾 Data Storage

### Current Session (POC)
- **Storage:** Browser localStorage
- **Data:** Temporary collection items
- **Persistence:** Session-based (cleared on browser close or manual clear)
- **Format:** JSON

### Future Integration
- POST to Collection service (when available)
- User authentication
- Cloud sync
- Export to CSV/JSON

---

## 🧪 Testing Requirements

### Unit Tests
- Service methods
- Component logic
- Price threshold calculations
- Data transformations

### Integration Tests
- API integration
- End-to-end workflow
- Error scenarios
- Offline handling

### User Acceptance Tests
1. User can search for "Black Lotus" and add 1 copy from Alpha set
2. Valuable card alert appears for cards > $50
3. Cash register sound plays for valuable cards
4. User can add multiple quantities
5. User can switch between foil/non-foil
6. Session summary updates correctly

---

## 📦 Deliverables

### Phase 1: MVP (Week 1-2)
- ✅ Card search with autocomplete
- ✅ Set selector dropdown with symbols
- ✅ Printing selector with images
- ✅ Finish & quantity selector
- ✅ Value alert system
- ✅ Basic session summary

### Phase 2: Polish (Week 3)
- ✅ Responsive design
- ✅ Error handling
- ✅ Loading states
- ✅ Image caching
- ✅ Keyboard navigation

### Phase 3: Enhancement (Week 4+)
- ✅ Advanced filtering
- ✅ Bulk import
- ✅ Export to CSV
- ✅ Settings panel (threshold, sound toggle)
- ✅ Dark mode

---

## 🎯 Success Metrics

### User Experience
- Time to add a card: < 15 seconds
- Error rate: < 5%
- User satisfaction: > 4.5/5

### Performance
- Initial load: < 2 seconds
- Autocomplete response: < 500ms
- Image load: < 1 second
- Price check: < 800ms

### Functionality
- Accurate card matching: 100%
- Correct price threshold alerts: 100%
- No data loss during session: 100%

---

## 📝 Notes

- This is a **Proof of Concept** - Collection persistence will be added later
- User authentication is **not required** for POC
- Focus on **speed and usability** over feature completeness
- Cash register sound should be **fun, not annoying**
- Design should feel **professional and polished**

---

**Version:** 1.0
**Last Updated:** 2025-12-26
**Status:** Ready for development
