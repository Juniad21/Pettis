# Nearby Services Map (Module 2, Anik)

Users find veterinary clinics, pet hospitals, pet stores, groomers and trainers or boarding near them on an
interactive map. The page is `/nearby` ("Nearby Services" in the top navigation). Login is required.

## What it does

- **Search near a point:** "Use my location" (browser geolocation). If it is denied or unavailable, the page uses
  central Dhaka and says so.
- **Filters:** radius (1-30 km), category chips (All, Vet clinics, Pet hospitals, Pet stores, Grooming, Training and
  boarding), free-text search, "Open now", minimum rating and sort (nearest, highest rated, name).
- **Results:** name, category, distance, rating and number of ratings, open or closed, address, and "Directions"
  (a plain Google Maps link, no key), "Call" and "Website" when available. Sample entries carry a "Sample" badge.
  OpenStreetMap places show "Rating not available" and list phone, website and opening hours when the map data
  has them.
- **Map:** one marker per place and a blue marker for the search centre. Clicking a marker highlights its card;
  clicking a card's name pans the map. The view fits the results.
- **Saved places:** the heart saves a place. The "Saved" tab lists them with current details.

## It works without any keys

| Keys set | Place data | Map |
| --- | --- | --- |
| none | Real places from OpenStreetMap (free Overpass API); sample directory if Overpass is down | Leaflet + OpenStreetMap tiles |
| browser key only | OpenStreetMap, then sample directory | Google Maps JavaScript API |
| server key only | Google Places (New) | Leaflet + OpenStreetMap tiles |
| both | Google Places (New) | Google Maps JavaScript API |

### Provider order

Every search tries the providers in this order and the response field `source` says which one answered:

1. **`GOOGLE`**: Google Places (New), only when the server key is set and the call succeeds.
2. **`OPENSTREETMAP`**: the free [Overpass API](https://wiki.openstreetmap.org/wiki/Overpass_API) (no key, no
   cost), when Google is not configured or fails. Banner: "Showing real places from OpenStreetMap (community data,
   may be incomplete, no ratings)". If Google failed, the banner also says why.
3. **`SAMPLE`**: the fictional sample directory, when Overpass is turned off or also fails (timeout, HTTP error,
   bad response). The banner then says "Live data unavailable (...), showing sample data.", or the original
   "Showing sample data: ..." notice when no provider was tried.

A provider problem never fails the request and never returns a `500`. If the Google Maps script fails to load or Google reports an auth failure, the page
switches to the OpenStreetMap map and shows a small notice.

## Data flow

```
/nearby page ──GET /api/nearby/places──> NearbyPlaceController (login, 30 searches/min per user)
                                           └─> NearbyPlaceService (validation, distance, filters, sort)
                                                 ├─> 1. GooglePlacesService ──X-Goog-Api-Key──> Places API (New)
                                                 │     (in-memory cache, 30 min, max 500 entries)
                                                 ├─> 2. OverpassService ──POST data=<QL>──> overpass-api.de (no key)
                                                 │     (in-memory cache, 5 min, max 300 entries)
                                                 └─> 3. nearby_sample_places (fallback: both unavailable)

Map tiles are drawn in the browser: Google Maps JavaScript API (browser key) or Leaflet + OpenStreetMap (no key).
```

The browser never calls `places.googleapis.com` and never receives the Places key. Only the Maps JavaScript key
(`NEXT_PUBLIC_GOOGLE_MAPS_API_KEY`) is in the browser, and it should be restricted to your site's referrers.

### Google Places requests

- Vet clinics: `POST /places:searchNearby` with `includedTypes: ["veterinary_care"]`; pet stores: `["pet_store"]`.
  Both use a `locationRestriction` circle, `maxResultCount: 20` and `rankPreference: DISTANCE`. "All" runs both and
  merges them.
- Pet hospitals (`"animal hospital"`), grooming (`"pet grooming"`), training and boarding
  (`"dog training OR pet boarding"`) and any free-text search: `POST /places:searchText` with a `locationBias` circle
  of the same radius. Results outside the radius are dropped.
- Details: `GET /places/{placeId}`.
- Field mask (only these fields are requested): `id, displayName, formattedAddress, location, rating,
  userRatingCount, googleMapsUri, websiteUri, nationalPhoneNumber, currentOpeningHours`.
- The key is sent only in the `X-Goog-Api-Key` header, never in a URL, never logged and never in an error message.
- Results are cached per (latitude and longitude rounded to 3 decimals, about 100 m; category; radius; query) for
  `NEARBY_CACHE_MINUTES` (default 30).
- "Open now" and "minimum rating" are applied by the backend after fetching, so they do not cost extra calls.

### OpenStreetMap (Overpass) requests

- `POST {nearby.overpass.url}` (default `https://overpass-api.de/api/interpreter`) with the form field
  `data=<Overpass QL>`, header `User-Agent: Pettis-Student-Project/1.0 (...)`, connect timeout 3 s and a short
  read timeout (`[timeout:8]` in the query by default).
- The query asks for **nodes and ways** (`out tags center`, so ways get a centre point) within the radius (plus
  200 m) of the search point, at most 150 elements. Tags and categories:

  | OSM tag | Category |
  | --- | --- |
  | `amenity=veterinary` | `VET_CLINIC` |
  | `shop=pet` | `PET_STORE` |
  | `shop=pet_grooming` | `GROOMING` |
  | `amenity=animal_boarding`, `amenity=animal_shelter`, `amenity=animal_training` | `TRAINING_BOARDING` |
  | `shop=animal_feed` (anything else pet related) | `OTHER` |

  A category filter only asks for that category's tags. OpenStreetMap has no separate tag for pet hospitals, so
  `PET_HOSPITAL` returns no OpenStreetMap places (the banner suggests "Vet clinics").
- Each element becomes a normal place: id `osm-<type>-<id>` (for example `osm-node-123456`), name (or
  "Unnamed pet service"), address from `addr:*` tags (or `addr:full`), `phone`/`contact:phone` (first number),
  `website`/`contact:website` (http(s) only), `opening_hours` text as `openingHours`, `mapsUrl` = the
  openstreetmap.org page, and the haversine distance from the search point. `rating`, `ratingCount` and `openNow`
  are always `null`: they are never invented.
- Places outside the radius or of another category are dropped; results are nearest first, then the chosen sort
  is applied (by rating falls back to nearest). The **minimum rating filter is skipped** for OpenStreetMap results
  (the banner says so) instead of hiding every place; "Open now" still applies, so it hides them (also explained).
- Free-text search (`q`) is matched against the name and address after fetching.
- Identical searches (latitude and longitude rounded to 3 decimals, radius, category) are cached in memory for
  **5 minutes**; failures are not cached. The existing per-user limit (30 searches a minute) covers these calls too.
- Settings (all optional, `backend/.env`): `NEARBY_OVERPASS_URL` (another Overpass instance),
  `NEARBY_OVERPASS_ENABLED=false` (skip straight to sample data), `NEARBY_OVERPASS_TIMEOUT_SECONDS` (2-25, default 8).

## Endpoints

Login required on every endpoint. Errors use `{"message": "...", "fieldErrors": {...}}`.

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/nearby/status` | `{placesConfigured, defaultRadiusKm, maxRadiusKm, categories: [{value, label}]}` |
| GET | `/api/nearby/places?lat=&lng=&radiusKm=&category=&q=&openNow=&minRating=&sort=` | `{places, source, notice, placesConfigured, lat, lng, radiusKm, category, sort}` |
| GET | `/api/nearby/places/{placeId}` | Current details of a Google, OpenStreetMap (`osm-...`) or sample place |
| GET | `/api/nearby/favorites?lat=&lng=` | Own saved places, newest first (`lat`/`lng` optional, for distances) |
| POST | `/api/nearby/favorites` | `{placeId, name, category}`; idempotent |
| DELETE | `/api/nearby/favorites/{placeId}` | `204`; idempotent |

The search response's `source` is `GOOGLE`, `OPENSTREETMAP` or `SAMPLE` (see "Provider order").

Each place: `{placeId, name, category, address, latitude, longitude, rating, ratingCount, openNow, phone,
websiteUrl, mapsUrl, distanceKm, source, openingHours}` where the place's `source` is `google`, `openstreetmap` or
`sample` and any field except `placeId`, `name`, `category` and `source` may be `null`. `openingHours` is the raw
OpenStreetMap text (for example `Sa-Th 09:00-21:00`) and is only set for OpenStreetMap places.

Validation: `lat` -90..90, `lng` -180..180 (both required), `radiusKm` 1..`NEARBY_MAX_RADIUS_KM` (30; default 5),
`category` one of `VET_CLINIC, PET_HOSPITAL, PET_STORE, GROOMING, TRAINING_BOARDING, OTHER` (or `ALL`/empty),
`q` at most 100 characters, `minRating` 0..5, `sort` `distance` (default), `rating` or `name`.

## Stored data

Tables are created by `ddl-auto=update`:

- `nearby_saved_places`: `id, user_id, place_id, name, category, created_at`, unique `(user_id, place_id)`. Only the
  place id, a display name and the category are stored, never addresses, phone numbers or ratings, so details always
  come fresh from Google, OpenStreetMap (`osm-...` ids, looked up by id through Overpass) or the sample table. If details cannot be fetched, the saved place is still listed with
  its name and "Details unavailable". Up to 100 saved places per user.
- `nearby_sample_places`: 12 fictional demo entries around Dhaka (for example "Sample Vet Clinic 1 (demo data)"),
  inserted on startup only when the table is empty, so restarting never duplicates them. They are not real
  businesses; phone numbers use the non-existent `+000` code.

## Keys (both optional)

| Variable | Where | What |
| --- | --- | --- |
| `GOOGLE_PLACES_API_KEY` | `backend/.env` | Server key for Places API (New). Never sent to the browser. |
| `NEXT_PUBLIC_GOOGLE_MAPS_API_KEY` | `frontend/.env.local` | Browser key for the Maps JavaScript API. Visible in the page by design. |
| `GOOGLE_PLACES_BASE_URL`, `NEARBY_DEFAULT_RADIUS_KM`, `NEARBY_MAX_RADIUS_KM`, `NEARBY_CACHE_MINUTES` | `backend/.env` | Optional overrides |
| `NEARBY_OVERPASS_URL`, `NEARBY_OVERPASS_ENABLED`, `NEARBY_OVERPASS_TIMEOUT_SECONDS` | `backend/.env` | OpenStreetMap fallback (no key; all optional) |

Restart the backend after changing backend variables, and restart `npm run dev` (or rebuild) after changing the
frontend one, because `NEXT_PUBLIC_*` values are built into the page.

### Creating the keys in Google Cloud Console

1. Open https://console.cloud.google.com/, create or pick a project.
2. **APIs & Services > Library:** enable **Maps JavaScript API** and **Places API (New)**.
3. Google may ask you to link a **billing account** before these APIs work. The app works without them: it then
   uses real OpenStreetMap places (or the sample directory) and the OpenStreetMap map.
4. **APIs & Services > Credentials > Create credentials > API key**, twice:
   - **Browser key:** *Application restrictions* = **Websites (HTTP referrers)**, add `http://localhost:3000/*` (and
     your tunnel or deployed URL, for example `https://your-tunnel.example.com/*`). *API restrictions* = **Maps
     JavaScript API** only. Put it in `NEXT_PUBLIC_GOOGLE_MAPS_API_KEY`.
   - **Server key:** *API restrictions* = **Places API (New)** only. Do not use a referrer restriction (requests come
     from the backend); restrict it by IP address if your server has a fixed one. Put it in `GOOGLE_PLACES_API_KEY`.
5. Never put the server key in a `NEXT_PUBLIC_*` variable.

## Quota protection

- Searches are rate limited to 30 per minute per user (`429 "Too many searches. Please wait a minute and try
  again."`).
- The page waits 400 ms after typing or sliding before searching.
- Google answers are cached in memory (30 minutes by default, at most 500 entries).
- In the Saved tab, after one Google (or Overpass) failure the remaining favorites from that source are not retried
  in the same request.
- OpenStreetMap answers are cached for 5 minutes, and the public Overpass server is asked politely (descriptive
  User-Agent, short timeout, at most 150 elements).

## Tests

`backend/src/test/java/com/pettis/NearbyUnitTests.java` (plain JUnit, no database or network; Google is a fake local
server): parsing (normal, missing fields, empty), haversine, sample fallback with no key and when Google fails,
category, radius, text and open-now filters, sort order, validation, cache window and request shape, error messages
without the key, favorites idempotent and per user and surviving a Google outage, and the 429 rate limit.
OpenStreetMap: mapping a hard-coded Overpass JSON answer (ids, way centres, address, phone, website, hours, no
ratings), radius/category filtering and nearest-first order, the query shape, the 5-minute cache (and failures not
cached), the provider order Google -> OpenStreetMap -> sample in every combination, HTTP 429/504, bad JSON and
timeouts falling back to sample data, the POST form body and User-Agent (fake local server), and saving and
listing `osm-...` places.
