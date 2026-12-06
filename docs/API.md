# Pettis API

Stage details: Stage 2 in [vaccinations-api.md](vaccinations-api.md), Stage 3 in
[health-records-api.md](health-records-api.md). Errors always use `{"message": "...", "fieldErrors": {...}}`.

## Stage 5: AI Pet Assistant

Details: [assistant.md](assistant.md). Login required on every endpoint. Another user's pet id returns `404`.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/assistant/status` | - | `200 {aiConfigured, model}` | `401` |
| GET | `/api/assistant/history` | - | `200 [{id, role, content, petId, petName, fallback, createdAt}]` (last 50, oldest first) | `401` |
| POST | `/api/assistant/chat` | `{message (1-1000 chars), petId?}` | `200 {userMessage, reply}`; `reply.fallback=true` when offline tips were used | `400`, `401`, `404` |
| DELETE | `/api/assistant/history` | - | `204` | `401` |

## Stage 4: Education Hub

Details: [education.md](education.md). Login required on every endpoint. `lang` is `en`, `bn` or `hi` (default `en`);
any other value returns `400`. Bookmarks always belong to the logged-in user. Google API failures never cause a `500`.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/education/status` | - | `200 {youtubeConfigured, translateConfigured}` | `401` |
| GET | `/api/education/languages` | - | `200 [{code, name, nativeName}]` | `401` |
| GET | `/api/education/categories` | - | `200 [{value, label}]` | `401` |
| GET | `/api/education/resources?category=&species=&lang=&q=` | - | `200 [{id, title, summary, category, species, lang, translated, bookmarked}]` | `400`, `401` |
| GET | `/api/education/resources/{id}?lang=` | - | `200 {id, title, summary, content, category, species, originalLanguage, requestedLang, lang, source, translated, note, videoQuery, bookmarked, createdAt}`; `source` is `ORIGINAL`, `MANUAL`, `API` or `FALLBACK` | `400`, `401`, `404` |
| GET | `/api/education/videos?resourceId=` or `?q=&lang=` | - | `200 {query, configured, available, videos: [{videoId, title, channelTitle, thumbnailUrl, watchUrl}], searchUrl, message}` | `400`, `401`, `404` |
| GET | `/api/education/bookmarks?lang=` | - | `200 [ResourceSummary]` (own bookmarks, newest first) | `400`, `401` |
| POST | `/api/education/bookmarks/{resourceId}` | - | `200 {resourceId, bookmarked: true}` (idempotent) | `401`, `404` |
| DELETE | `/api/education/bookmarks/{resourceId}` | - | `200 {resourceId, bookmarked: false}` (idempotent) | `401`, `404` |

## Module 2: Lost & Found (Junaid)

Details: [lost-found.md](lost-found.md). Login required on every endpoint. Another user's report returns `404` for
update, delete and resolve. List items mask the phone and omit the email; full contact details only come from
`GET /api/lost-found/reports/{id}`. Weather failures never cause a `500`: they return `available=false`.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/lost-found/reports?type=&species=&status=&q=&eventDateFrom=&nearLat=&nearLng=&radiusKm=&sort=&page=&size=` | - | `200 {items: [{id, type, status, petName, species, breed, color, sizeLabel, gender, photoUrl, eventDate, locationText, descriptionPreview, distanceKm, maskedPhone, contactAvailable, isMine, createdAt, resolvedAt}], page, size, totalElements, totalPages}`; `status` defaults to `OPEN`; `size` max 50 | `400`, `401` |
| GET | `/api/lost-found/reports/mine` | - | `200 [PetReportSummary]` (own reports incl. resolved, newest first) | `401` |
| GET | `/api/lost-found/reports/{id}` | - | `200 {id, type, status, petId, petName, species, breed, color, sizeLabel, gender, approxAgeYears, description, distinguishingMarks, photoUrl, eventDate, locationText, latitude, longitude, contactName, contactPhone, contactEmail, reporterName, isMine, createdAt, updatedAt, resolvedAt}` | `401`, `404` |
| POST | `/api/lost-found/reports` | `{type, petId?, petName?, species, breed?, color, sizeLabel?, gender?, approxAgeYears?, description, distinguishingMarks?, photoUrl?, eventDate, locationText, latitude?, longitude?, contactName, contactPhone, contactEmail?}` | `201 PetReportResponse` | `400` (incl. future date, half a coordinate pair, more than 20 open reports), `401` |
| PUT | `/api/lost-found/reports/{id}` | same as POST | `200 PetReportResponse` | `400`, `401`, `404` |
| DELETE | `/api/lost-found/reports/{id}` | - | `204` | `401`, `404` |
| PATCH | `/api/lost-found/reports/{id}/resolved` | `{resolved: boolean}` | `200 PetReportResponse` (`RESOLVED` + `resolvedAt`, or reopened) | `400`, `401`, `404` |
| GET | `/api/lost-found/reports/{id}/matches` | - | `200 [{report: PetReportSummary, score (30-100), reasons: [String]}]` (top 5, same species only) | `401`, `404` |
| GET | `/api/lost-found/compare?ids=1,2,3` | - | `200 {reports: [PetReportSummary], fields: [{field, label, values, flag: MATCH\|DIFFERENT\|UNKNOWN}]}` | `400` (not 2-3 distinct ids), `401`, `404` |
| GET | `/api/lost-found/reports/{id}/weather` | - | `200 {available, message, level: GOOD\|CAUTION\|POOR, reasons, tips, temperatureC, apparentTemperatureC, windKmh, precipitationMm, rainProbability, weatherCode, conditions, bestWindowStart, bestWindowEnd, bestWindowLevel, placeName, latitude, longitude, attribution}` | `401`, `404` |
| GET | `/api/lost-found/weather?lat=&lng=` | - | `200 WeatherAdvice` | `400`, `401` |
| POST | `/api/lost-found/photo` | multipart `file` (JPG, PNG, WEBP, GIF; max 5 MB) | `200 {url}` | `400`, `401`, `413` |

## QR scan + Lost & Found link (Junaid)

Details: [lostfound-qr-link.md](lostfound-qr-link.md). The two `/api/public/lost-found` endpoints need no login; the
others need a login and return `404` for someone else's report. The public status shows only what the QR page
already shows, plus the open missing report's photo, description, date and area. Sightings are rate limited
(5 per tag per client and 20 per client per hour); a filled honeypot returns `202` and saves nothing.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/public/lost-found/by-tag/{tagCode}` | - | `200 {missing, reportId, petName, petPhotoUrl, description, missingSince, lastSeenLocationText}` (only `petName` when not missing) | `404` |
| POST | `/api/public/lost-found/by-tag/{tagCode}/sighting` | `{message (1-500), finderName?, finderPhone?, finderEmail?, latitude?, longitude?, locationText?, website (honeypot)}` | `201 {ok: true}` (`202` when the honeypot is filled) | `400`, `404`, `429` |
| GET | `/api/lost-found/reports/{id}/activity` | - | `200 [{type: REPORT_CREATED\|SCAN\|SIGHTING\|FOUND, at, locationText, latitude, longitude, finderName, finderPhone, finderEmail, message, seenByOwner, reason, daysMissing}]` newest first; marks sightings as seen | `401`, `404` |
| GET | `/api/lost-found/pets/missing-ids` | - | `200 [petId]` (own pets with an OPEN missing report) | `401` |
| GET | `/api/lost-found/pets/{petId}/open-missing-report` | - | `200 {reportId}` | `401`, `404` |
| POST | `/api/lost-found/follow-up/run?reportId=` | - | `200 {checked, sent, skipped, failed, message}` (without `reportId`: the 3-day rules on own reports; with it: that report's reminder now) | `401`, `404`, `429` |
| PATCH | `/api/lost-found/reports/{id}/resolved` (extended) | `{resolved, reason?: FOUND_VIA_QR_SCAN\|FOUND_OTHER_WAY\|NO_LONGER_MISSING, note? (300)}` | `200 PetReportResponse` + `resolvedReason, resolvedNote, daysMissing`; a MISSING report without a reason gets `FOUND_VIA_QR_SCAN` if the tag was scanned or a finder wrote in after it was created, else `FOUND_OTHER_WAY`; reopening clears both | `400`, `401`, `404` |

`POST /api/lost-found/reports` and `PUT /api/lost-found/reports/{id}` now also return `400` ("This pet already has an
open missing report (report #n)", on `petId`) when the pet already has another OPEN MISSING report.

## Module 2: Nearby Services Map (Anik)

Details: [nearby.md](nearby.md). Login required on every endpoint. Place data comes from Google Places (New) when the
server key is set, otherwise from a fictional sample directory (`source: "sample"`). Google failures never cause a
`500`: search falls back to sample data with a `notice`. The Places key never appears in any response. Saved places
always belong to the logged-in user.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/nearby/status` | - | `200 {placesConfigured, defaultRadiusKm, maxRadiusKm, categories: [{value, label}]}` | `401` |
| GET | `/api/nearby/places?lat=&lng=&radiusKm=&category=&q=&openNow=&minRating=&sort=` | - | `200 {places: [{placeId, name, category, address, latitude, longitude, rating, ratingCount, openNow, phone, websiteUrl, mapsUrl, distanceKm, source, openingHours}], source: GOOGLE\|OPENSTREETMAP\|SAMPLE, notice, placesConfigured, lat, lng, radiusKm, category, sort}` | `400` (lat -90..90, lng -180..180, radiusKm 1..30, unknown category or sort, q over 100 chars, minRating 0..5), `401`, `429` (over 30 searches a minute) |
| GET | `/api/nearby/places/{placeId}` | - | `200 NearbyPlaceItem` (Google id, `osm-{node\|way\|relation}-{id}` or `sample-{id}`) | `400`, `401`, `404`, `503` (live details unavailable) |
| GET | `/api/nearby/favorites?lat=&lng=` | - | `200 [{placeId, name, category, savedAt, detailsAvailable, place}]` (own, newest first; `place` is `null` when details cannot be fetched) | `400`, `401` |
| POST | `/api/nearby/favorites` | `{placeId, name (1-200), category}` | `200 {placeId, name, category, savedAt, detailsAvailable: false, place: null}` (idempotent: saving again returns the existing one; no Google call, so use `GET /api/nearby/favorites` for details) | `400` (incl. more than 100 saved), `401`, `404` (unknown sample id) |
| DELETE | `/api/nearby/favorites/{placeId}` | - | `204` (idempotent) | `400`, `401` |

## Module 2: SOS Requests (Moinuddin)

Details: [sos.md](sos.md). Login required on every endpoint. Another user's request (or pet, on create) returns
`404`. At most 3 active (OPEN or ACKNOWLEDGED) requests per owner. Status flow: OPEN to ACKNOWLEDGED, RESOLVED or
CANCELLED; ACKNOWLEDGED to RESOLVED or CANCELLED; RESOLVED and CANCELLED are final. A CRITICAL request sends an ntfy
push to the owner's own topic; a failed push never blocks saving.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| POST | `/api/sos` | `{petId, assistanceType, urgency?, description (1-1000), incidentAddress (1-300), latitude?, longitude?, landmark?, contactPhone, contactName?}` | `201 {id, petId, petName, species, breed, ageYears, petPhotoUrl, assistanceType, urgency, status, description, incidentAddress, latitude, longitude, landmark, contactPhone, contactName, responderNote, firstAidTip, allowedNextStatuses, editable, deletable, createdAt, updatedAt, resolvedAt}` | `400` (incl. half a coordinate pair), `401`, `404` (pet), `409` (3 active requests) |
| GET | `/api/sos?status=OPEN\|ACKNOWLEDGED\|RESOLVED\|CANCELLED` | - | `200 [SosResponse]` (own, newest first) | `400`, `401` |
| GET | `/api/sos/summary` | - | `200 {total, active, maxActive, canCreate, countsByStatus, countsByAssistanceType}` | `401` |
| GET | `/api/sos/{id}` | - | `200 SosResponse` | `401`, `404` |
| PUT | `/api/sos/{id}` | as POST without `petId` | `200 SosResponse` | `400`, `401`, `404`, `409` (not OPEN) |
| PATCH | `/api/sos/{id}/status` | `{status, responderNote? (500)}` | `200 SosResponse` (`resolvedAt` set on RESOLVED) | `400`, `401`, `404`, `409` (transition not allowed) |
| DELETE | `/api/sos/{id}` | - | `204` | `401`, `404`, `409` (still OPEN or ACKNOWLEDGED) |

### SOS Requests: Community board and offers

Details: [sos.md](sos.md#community-sos-board). Login required. The board shows other users' OPEN (up to 48 hours
old) and ACKNOWLEDGED requests, most urgent first; never the phone, email, contact name, landmark, exact address or
exact coordinates (only the first name, an approximate area and coordinates rounded to 2 decimals). The exact
contact is only given to the owner and, while ACKNOWLEDGED, to the accepted responder. A request the caller may not
see is `404`. Offers: not on your own request (`400`), only while OPEN, one active offer per helper per request, at
most 10 per hour (`429`).

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/sos/board?type=&urgency=&status=OPEN\|ACKNOWLEDGED&q=&page=&size=` | - | `200 {items: [{id, assistanceType, urgency, status, description, petName, species, breed, ageYears, ownerFirstName, area, approxLatitude, approxLongitude, createdAt, offersCount, offeredByMe, helpOnTheWay}], page, size, totalElements, totalPages}` (`q` searches the area, max 100; `size` 1-50, default 20) | `400`, `401` |
| GET | `/api/sos/board/{id}` | - | `200 {request: SosBoardItem, viewerRole: OWNER\|RESPONDER\|VIEWER, canOffer, myOffer, responderFirstName, responderMessage, responderEtaMinutes, acceptedAt, thankYouNote, firstAidTip, contact: {incidentAddress, latitude, longitude, landmark, contactName, contactPhone} \| null}` | `401`, `404` |
| POST | `/api/sos/{id}/offers` | `{message? (300), etaMinutes? (1-600)}` | `201 {offer: {id, helperFirstName, message, etaMinutes, status, createdAt}, request: SosBoardItem}`; notifies the owner (ntfy) | `400` (own request, validation), `401`, `404`, `409` (not OPEN, already offered), `429` |
| DELETE | `/api/sos/{id}/offers/{offerId}` | - | `200 SosOfferView` with `status: WITHDRAWN` (own PENDING offer only) | `401`, `404`, `409` |
| POST | `/api/sos/{id}/offers/{offerId}/accept` | - | `200 SosResponse`; request `ACKNOWLEDGED`, offer `ACCEPTED`, other pending offers `DECLINED`; notifies the helper (ntfy) | `401`, `404` (not the owner, unknown offer), `409` |
| GET | `/api/sos/my-offers` | - | `200 [{offer: SosOfferView, request: SosBoardItem}]` newest first | `401` |
| PATCH | `/api/sos/{id}/thank-you` | `{note? (300)}` | `200 SosResponse` (owner only, after RESOLVED) | `400`, `401`, `404`, `409` |

The existing `/api/sos` endpoints are unchanged. `SosResponse` gains (additive): `publicArea`, `offers` (single
request answers; `null` in the list), `pendingOffersCount`, `responderFirstName`, `acceptedOffer`, `acceptedAt`,
`canAcceptOffers`, `thankYouNote`. Resolving or cancelling also declines pending offers.
