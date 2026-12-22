# Module 2: Lost & Found Pets (Junaid)

Pet safety, discovery and community. Users report **missing** or **found** pets with a photo, description, location
and contact details. Anyone logged in can search the board, open a report, see **possible matches** (missing ↔ found),
**compare** 2-3 reports side by side, and check whether it is a good time to go out and search, using the free
**Open-Meteo** weather API (no key needed, free for non-commercial use).

## Pages

| Page | Path | What it does |
| --- | --- | --- |
| Board | `/lost-found` | Tabs All / Missing / Found / My reports, search box, species and status filters, "Near me" (browser location, 5/10/25/50 km, nearest first), compare checkboxes (max 3) with a floating "Compare (n)" button, pagination |
| New report | `/lost-found/new` (`?type=FOUND` preselects Found) | Missing/Found toggle, optional "Pick one of my pets" (read-only use of `/api/pets`), photo upload, location + "Use my current location", contact prefilled from the account, "Check search conditions" |
| Report | `/lost-found/{id}` | Photo, details, contact card (`tel:` / `mailto:`), "Open in Maps" (plain Google Maps URL), search-conditions card, possible matches with score bars and reasons, owner actions: Edit, Delete, Mark as reunited / Reopen |
| Edit | `/lost-found/{id}/edit` | Same form, owner only |
| Compare | `/lost-found/compare?ids=1,2,3` | 2-3 reports side by side; matching rows green, differing rows amber |

Code: `frontend/src/app/(app)/lost-found/`, `frontend/src/features/lostfound/components/`, `frontend/src/features/lostfound/utils/lostFoundFormat.js`.

## Data flow

```
Next.js page ──> /api/lost-found/* (PetReportController, JWT required)
                   ├─> PetReportService ──> PetReportRepository ──> PostgreSQL table pet_reports
                   │         └─> PetRepository.findByIdAndOwner (read-only: "is this petId mine?")
                   ├─> PetReportPhotoService ──> PhotoStorageService (existing: Cloudinary or local uploads)
                   └─> LostFoundWeatherService ──> Open-Meteo forecast API (+ geocoding API if no coordinates)
```

Backend classes: `lostfound/model/PetReport` (+ enums `PetReportType`, `PetReportStatus`, `PetReportSize`, `PetReportGender`),
`lostfound/repository/PetReportRepository`, `lostfound/dto/PetReportDtos`, `lostfound/service/PetReportService`, `lostfound/service/PetReportPhotoService`,
`lostfound/external/LostFoundWeatherService`, `lostfound/external/LostFoundWeatherProperties`, `lostfound/controller/PetReportController`,
`lostfound/exception/PetReportFieldException` + `lostfound/exception/LostFoundExceptionHandler` (field errors for this controller only).
Every name is prefixed `PetReport` or `LostFound` so it cannot collide with other Module 2 features.

## Endpoints

All under `/api/lost-found`, login required (`401` otherwise). Errors use `{"message": "...", "fieldErrors": {...}}`.

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/reports?type=&species=&status=&q=&eventDateFrom=&nearLat=&nearLng=&radiusKm=&sort=&page=&size=` | All optional. `status` defaults to `OPEN` (`RESOLVED` or `ALL` also work). `q` searches name, breed, color, description and location (case-insensitive). Near-me needs `nearLat`+`nearLng`, `radiusKm` default 10 (max 200), `sort=nearest` or `newest`. `size` max 50. Returns `{items: [PetReportSummary], page, size, totalElements, totalPages}` |
| GET | `/reports/mine` | Your reports, newest first, including resolved |
| GET | `/reports/{id}` | Full report with contact fields, `reporterName`, `isMine` |
| POST | `/reports` | `201`. Max 20 open reports per user (`400` beyond) |
| PUT | `/reports/{id}` | Owner only (`404` for anyone else) |
| DELETE | `/reports/{id}` | `204`. Owner only (`404` for anyone else) |
| PATCH | `/reports/{id}/resolved` | Body `{"resolved": true}` (reunited) or `false` (reopen). Owner only |
| GET | `/reports/{id}/matches` | Up to 5 `{report, score, reasons}` with score ≥ 30 |
| GET | `/compare?ids=1,2[,3]` | `{reports, fields: [{field, label, values, flag: MATCH|DIFFERENT|UNKNOWN}]}` |
| GET | `/reports/{id}/weather` | Search conditions at the report's location. Always `200` for an existing report |
| GET | `/weather?lat=&lng=` | Search conditions for the form |
| POST | `/photo` | Multipart `file`. Same rules as pet photos: JPG/PNG/WEBP, max 8 MB. Returns `{url}` |

## Table `pet_reports`

Created by Hibernate (`ddl-auto=update`). Indexes: `reporter_id`, `(type, status)`, `species`, `created_at`.

| Column | Type | Notes |
| --- | --- | --- |
| `id` | bigint identity | |
| `reporter_id` | bigint, not null | FK to `users`, **ON DELETE CASCADE** |
| `type` | varchar(10) | `MISSING` / `FOUND` |
| `status` | varchar(10) | `OPEN` (default) / `RESOLVED` |
| `pet_id` | bigint, null | One of the reporter's own pets. **No foreign key**, so deleting a pet never fails |
| `pet_name` | varchar(60), null | Often unknown for found pets |
| `species` | varchar(40) | Required |
| `breed` | varchar(60), null | |
| `color` | varchar(60) | Required |
| `size_label` | varchar(10), null | `SMALL` / `MEDIUM` / `LARGE` |
| `gender` | varchar(10) | `MALE` / `FEMALE` / `UNKNOWN` (default) |
| `approx_age_years` | int, null | 0-40 |
| `description` | text | Required, max 1000 characters |
| `distinguishing_marks` | varchar(300), null | Collar, scars, microchip number (optional) |
| `photo_url` | varchar(600), null | Must be an http(s) URL |
| `event_date` | date | Last seen / found. Not in the future (app timezone) |
| `location_text` | varchar(200) | An area or street, not a home address |
| `latitude`, `longitude` | double, null | Both or neither; -90..90 and -180..180 |
| `contact_name` | varchar(100) | Required |
| `contact_phone` | varchar(30) | Required |
| `contact_email` | varchar(150), null | Valid email |
| `created_at`, `updated_at` | timestamp | |
| `resolved_at` | timestamp, null | Set when marked reunited, cleared on reopen |

## Match score

`PetReportService.scoreMatch(a, b)` is a static, unit-tested method. A MISSING report is compared with OPEN FOUND
reports (and the other way round) of **the same species only**: a different species always scores 0.

| Part | Weight | Rule | Example reason |
| --- | --- | --- | --- |
| Color | 25 | Shared color words / words in the shorter color (gray=grey, tan=brown...) | `Same color: brown, white` |
| Date | 20 | Found on or after last seen: full points within 7 days, fading to 0 at 60 days; found before = 0 | `Found 3 days after last seen` |
| Breed | 15 | Same breed full, a shared word half. Skipped if either is blank, "mixed" or "unknown" | `Same breed: Labrador` |
| Distance | 15 | Full within 5 km, 0 beyond 50 km, linear between. **Skipped** if either has no coordinates | `4.2 km apart` |
| Size | 10 | Same full, neighbouring size 4. Skipped if unknown | `Same size: medium` |
| Keywords | 10 | Words (4+ letters) shared by description + distinguishing marks; 3 shared = full | `Shared details: bell, collar, limps` |
| Gender | 5 | Same full. **UNKNOWN on either side is neutral** (skipped) | `Same gender: male` |

The score is `100 × earned ÷ possible`, where *possible* only counts the parts that applied, so unknown details are
neutral rather than penalised. Results with score **≥ 30** are returned, best first, **top 5**. Every result carries
its reasons so the score is explainable.

## Search conditions (Open-Meteo)

`GET https://api.open-meteo.com/v1/forecast?latitude&longitude&current=temperature_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m&hourly=temperature_2m,precipitation_probability,wind_speed_10m,weather_code&forecast_days=2&timezone=auto`
(3 s connect / 6 s read timeouts, descriptive User-Agent).

- **POOR**: thunderstorm (codes 95-99), heavy rain (codes 65/67/82 or ≥ 7.6 mm/h), wind > 40 km/h, feels-like < 5 °C or > 38 °C.
- **CAUTION**: rain chance > 50 %, wind > 25 km/h, feels-like < 10 °C or > 33 °C.
- **GOOD** otherwise.
- **Best window**: the 2 consecutive hours in the next 24 with the fewest problems; dark hours (before 06:00, from 19:00) cost extra.
- **Tips**: hot pavement, pets hide from rain, cold nights, wind, plus a general checklist.
- No coordinates: the first part of the location text is geocoded with
  `https://geocoding-api.open-meteo.com/v1/search?name=...&count=10`. The first result whose region or country appears
  in the rest of the location text wins ("Mirpur, Dhaka" → Mirpur, Dhaka Division, not Mirpur Khas, Pakistan),
  otherwise the first result. The card shows which place was used.
- Cached in memory for **15 minutes** per coordinates rounded to 2 decimals (about 1 km).
- Any failure (timeout, HTTP error, bad JSON, place not found) returns `available=false` with a short message.
  It never causes a `500` and never blocks the report page (weather loads separately).
- Attribution "Weather data by Open-Meteo.com" is shown on every card.
- Config (optional, blank falls back to the default): `WEATHER_BASE_URL`, `WEATHER_GEOCODING_URL`.

## Privacy

- Every endpoint needs a login. The **full phone and email appear only on the report detail** (`GET /reports/{id}`).
  List items, matches and compare return only a **masked phone** (`+880 17** ***345`) and `contactAvailable`.
- List items never include exact coordinates, only `distanceKm` when the user searched near themselves.
- The form tells users to share an area or street, not a home address. The searcher's own location is sent only
  for that search and is not stored.
- Only the reporter can edit, delete, resolve or reopen a report; anyone else gets `404` (the report's existence
  is not confirmed by a `403`).
- The detail page reminds people to meet in public and ask for proof of ownership.

## Tests

`backend/src/test/java/com/pettis/LostFoundUnitTests.java` (plain JUnit, no database or network): haversine, match
score weights and threshold, species rule, missing coordinates, neutral gender, compare flags, weather advisory levels
and best window, Open-Meteo parsing (normal and empty), geocoding choice, 15-minute cache, blank URL fallback,
ownership `404`s, the 20-open-report limit, future dates, the latitude/longitude pair rule and phone masking.
