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
server key is set, otherwise from real OpenStreetMap places (live Overpass, then the stored copy in
`nearby_real_places`). Provider failures never cause a `500`: search falls back with a `notice`. The Places key never appears in any response. Saved places
always belong to the logged-in user.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/nearby/status` | - | `200 {placesConfigured, defaultRadiusKm, maxRadiusKm, categories: [{value, label}]}` | `401` |
| GET | `/api/nearby/places?lat=&lng=&radiusKm=&category=&q=&openNow=&minRating=&sort=` | - | `200 {places: [{placeId, name, category, address, latitude, longitude, rating, ratingCount, openNow, phone, websiteUrl, mapsUrl, distanceKm, source, openingHours}], source: GOOGLE\|OPENSTREETMAP\|OPENSTREETMAP_STORED\|NONE, notice, placesConfigured, lat, lng, radiusKm, category, sort}` | `400` (lat -90..90, lng -180..180, radiusKm 1..30, unknown category or sort, q over 100 chars, minRating 0..5), `401`, `429` (over 30 searches a minute) |
| GET | `/api/nearby/places/{placeId}` | - | `200 NearbyPlaceItem` (Google id or `osm-{node\|way\|relation}-{id}`; old `sample-{id}` ids are `404`) | `400`, `401`, `404`, `503` (live details unavailable) |
| GET | `/api/nearby/favorites?lat=&lng=` | - | `200 [{placeId, name, category, savedAt, detailsAvailable, place}]` (own, newest first; `place` is `null` when details cannot be fetched) | `400`, `401` |
| POST | `/api/nearby/favorites` | `{placeId, name (1-200), category}` | `200 {placeId, name, category, savedAt, detailsAvailable: false, place: null}` (idempotent: saving again returns the existing one; no Google call, so use `GET /api/nearby/favorites` for details) | `400` (incl. more than 100 saved), `401`, `404` (old `sample-...` id) |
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

## Module 2: Communities and Messaging (Mashia)

Details: [communities.md](communities.md). Login required everywhere. Users only ever appear as
`{id, displayName}` (never email, phone or password hash). Communities and their threads are readable by every
logged-in user; only members post. A conversation the caller is not part of is `404`. Permission problems are
`403`. Limits: 30 messages per minute and 5 new threads per hour per user (`429`).
`UserRef = {id, displayName}`.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/communities?q=&topic=&mine=true\|false&page=&size=` | - | `200 {items: [{id, name, slug, description, topic, memberCount, threadCount, joined, myRole, createdAt}], page, size, totalElements, totalPages}` (`q` searches name and description, max 100; `size` 1-50, default 20) | `400`, `401` |
| POST | `/api/communities` | `{name (3-60), topic, description? (500)}` | `201 CommunityDetail {id, name, slug, description, topic, memberCount, threadCount, createdBy: UserRef, createdAt, joined, myRole, canPost, canModerate, owner}`; the caller is OWNER | `400`, `401`, `409` (name or slug taken, with `fieldErrors.name`) |
| GET | `/api/communities/{id}` | - | `200 CommunityDetail` | `401`, `404` |
| POST | `/api/communities/{id}/join` | - | `200 CommunityDetail` | `401`, `404`, `409` (already a member) |
| DELETE | `/api/communities/{id}/leave?transferTo=` | - | `204`; the OWNER must pass `transferTo` (a member's user id), who becomes OWNER | `400`, `401`, `404`, `409` (not a member; owner without `transferTo`; owner is the only member) |
| GET | `/api/communities/{id}/members` | - | `200 [{user: UserRef, role, joinedAt, me}]` owner first, then moderators, then members | `401`, `404` |
| PATCH | `/api/communities/{id}/members/{userId}/role` | `{role: OWNER\|MODERATOR\|MEMBER}` | `200 [MemberView]`; `OWNER` hands over ownership (caller becomes MODERATOR) | `400` (own role), `401`, `403` (not the owner), `404` |
| DELETE | `/api/communities/{id}?confirm=true` | - | `204` (threads, replies and memberships go too) | `401`, `403` (not the owner), `404`, `409` (other members and no `confirm=true`) |
| GET | `/api/communities/{id}/threads?page=&size=` | - | `200 {items: [{id, communityId, title, excerpt, author: UserRef, pinned, locked, replyCount, createdAt, lastActivityAt}], page, size, totalElements, totalPages}` pinned first, then most recently active | `400`, `401`, `404` |
| POST | `/api/communities/{id}/threads` | `{title (3-120), body (1-3000)}` | `201 ThreadSummary` | `400`, `401`, `403` (not a member), `404`, `429` |
| GET | `/api/threads/{threadId}?page=&size=` | - | `200 {id, community: {id, name, slug, topic}, title, body, author, pinned, locked, replyCount, createdAt, lastActivityAt, myRole, canReply, canModerate, replies: {items: [PostView], page, size, totalElements, totalPages}}`; `PostView = {id, threadId, author: UserRef\|null, body, createdAt, editedAt, deleted, mine, canEdit, canDelete}`, replies oldest first, removed ones as `body: "[removed]"`, `author: null` | `400`, `401`, `404` |
| POST | `/api/threads/{threadId}/posts` | `{body (1-2000)}` | `201 PostView` | `400`, `401`, `403` (not a member), `404`, `409` (locked) |
| PUT | `/api/posts/{postId}` | `{body (1-2000)}` | `200 PostView` (`editedAt` set) | `400`, `401`, `403` (not the author or no longer a member), `404`, `409` (removed, locked) |
| DELETE | `/api/posts/{postId}` | - | `200 PostView` with `deleted: true` (soft delete; author, OWNER or MODERATOR) | `401`, `403`, `404` |
| PATCH | `/api/threads/{threadId}/pin` | `{pinned: true\|false}` | `200 ThreadSummary` (OWNER or MODERATOR) | `400`, `401`, `403`, `404` |
| PATCH | `/api/threads/{threadId}/lock` | `{locked: true\|false}` | `200 ThreadSummary` (OWNER or MODERATOR) | `400`, `401`, `403`, `404` |
| GET | `/api/messages/conversations` | - | `200 [{id, otherUser: UserRef, lastMessage, lastMessageMine, lastMessageAt, unreadCount, blockedByMe, createdAt}]` newest activity first (an empty conversation only for the user who started it) | `401` |
| POST | `/api/messages/conversations` | `{userId}` | `200 ConversationView` (the existing one for that pair, or a new one) | `400` (yourself, `fieldErrors.userId`), `401`, `404` (user) |
| GET | `/api/messages/conversations/{id}/messages?afterId=&beforeId=&size=` | - | `200 {items: [{id, conversationId, sender: UserRef, mine, body, createdAt, readAt}], hasOlder}` oldest first; `afterId` = only newer (polling), `beforeId` = the page before, neither = newest page; `size` 1-100, default 30 | `400`, `401`, `404` |
| POST | `/api/messages/conversations/{id}/messages` | `{body (1-1000)}` | `201 MessageView` | `400`, `401`, `403 "Message could not be delivered"` (the recipient blocked you; nothing stored), `404`, `409` (you blocked them), `429` |
| PATCH | `/api/messages/conversations/{id}/read` | - | `200 {markedRead}` (the other person's unread messages) | `401`, `404` |
| GET | `/api/messages/unread-count` | - | `200 {count}` (all conversations) | `401` |
| GET | `/api/messages/users?query=` | - | `200 [{id, displayName, blockedByMe}]` display name match only, max 10, never the caller | `400` (under 2 or over 60 characters, `fieldErrors.query`), `401` |
| POST | `/api/messages/block/{userId}` | - | `200 {userId, blocked: true}` (idempotent) | `400` (yourself), `401`, `404` |
| DELETE | `/api/messages/block/{userId}` | - | `200 {userId, blocked: false}` (idempotent) | `401` |

## Module 2: Pet Posts (Pronoy)

Details: [posts.md](posts.md). Login required everywhere. Base path `/api/pet-posts` (`/api/posts/{postId}` already
belongs to the Communities discussions). Users only ever appear as `AuthorRef = {id, displayName}` (never email,
phone or password hash). Something the caller may not change (someone else's post or comment), a deleted post, and
a post hidden by 3+ reports (for everyone but its author) are all `404`. Limits per user per hour: 10 posts,
60 comments, 60 uploads (`429`).
`PostView = {id, author: AuthorRef, caption, petId, petName, species, tags[], media: [{id, type: IMAGE|VIDEO, url, position}], likeCount, commentCount, likedByMe, savedByMe, reportedByMe, canEdit, hiddenUnderReview, createdAt, updatedAt}`;
`PostPage = {items: [PostView], page, size, totalElements, totalPages}`.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/pet-posts?species=&tag=&q=&mine=&saved=&page=&size=` | - | `200 PostPage`, newest first; `size` 1-50, default 12 | `400` (`fieldErrors`), `401` |
| GET | `/api/pet-posts/mine?page=&size=` | - | `200 PostPage` (the caller's posts, hidden ones included with `hiddenUnderReview: true`) | `400`, `401` |
| GET | `/api/pet-posts/saved?page=&size=` | - | `200 PostPage` (posts the caller saved) | `400`, `401` |
| POST | `/api/pet-posts/media` | raw file body with its `Content-Type` (photos and videos), or multipart `file` (photos up to 5 MB); optional `?filename=` | `201 {type, url, publicId, contentType, size}` | `400` (`fieldErrors.file`: type or content), `401`, `413` (photo over 5 MB, video over 25 MB), `429` |
| POST | `/api/pet-posts` | `{caption (1-2000), petId?, petName? (60), species? (40), tags? [max 5], media? [{type, url, publicId?}] (max 6, max 1 VIDEO)}` | `201 PostView` | `400` (`fieldErrors.caption\|petId\|tags\|media`), `401`, `429` |
| GET | `/api/pet-posts/{id}` | - | `200 PostView` | `401`, `404` |
| PUT | `/api/pet-posts/{id}` | `{caption, tags?, media? [{id?, type, url, publicId?}]}` (`media` null = unchanged) | `200 PostView` | `400`, `401`, `404` (not the author) |
| DELETE | `/api/pet-posts/{id}` | - | `204` (soft delete) | `401`, `404` (not the author) |
| POST | `/api/pet-posts/{id}/like` | - | `200 {postId, liked, likeCount}` (toggle) | `401`, `404`, `409` (double click race) |
| POST | `/api/pet-posts/{id}/save` | - | `200 {postId, saved}` (toggle) | `401`, `404`, `409` |
| GET | `/api/pet-posts/{id}/comments?page=&size=` | - | `200 {items: [{id, postId, author: AuthorRef\|null, body, createdAt, editedAt, deleted, mine, canEdit, canDelete}], page, size, totalElements, totalPages}` oldest first, removed ones as `body: "[removed]"`, `author: null`; `size` default 20 | `400`, `401`, `404` |
| POST | `/api/pet-posts/{id}/comments` | `{body (1-500)}` | `201 CommentView` | `400`, `401`, `404`, `429` |
| PUT | `/api/pet-posts/comments/{commentId}` | `{body (1-500)}` | `200 CommentView` (`editedAt` set) | `400`, `401`, `404` (not the comment's author), `409` (removed) |
| DELETE | `/api/pet-posts/comments/{commentId}` | - | `200 CommentView` with `deleted: true` (comment author or post author) | `401`, `404` |
| POST | `/api/pet-posts/{id}/report` | `{reason: SPAM\|INAPPROPRIATE\|MISLEADING\|OTHER, note? (300)}` | `201 {postId, reported: true, message}` | `400` (own post, `fieldErrors`), `401`, `404`, `409` (already reported) |

### Real-time messenger, group chat, presence and notifications (Mashia)

Details: [communities.md](communities.md#real-time-stomp-over-websocket-with-a-polling-fallback). Login required.
`MessageView` (direct) and `RoomMessageView` (group) share the shape `{id, conversationId|communityId, sender:
UserRef, mine, body, createdAt, messageType: TEXT|STICKER|IMAGE|VIDEO, stickerKey, mediaUrl, mediaWidth,
mediaHeight, replyTo: {id, sender, messageType, preview, deleted}|null, deleted, editedAt, reactions: [{emoji,
count, mine, userIds}]}`; direct messages also carry `readAt` and `deliveredAt`. Send body (both kinds):
`{body? (max 1000), messageType?, stickerKey?, mediaUrl?, mediaPublicId?, mediaWidth?, mediaHeight?,
replyToMessageId?}`; plain `{body}` still works. Reaction body: `{emoji}` (one of 👍 ❤️ 😂 😮 😢 🐾; the same emoji again
removes it). A group chat is for members only (`403 "Join this community to use its group chat"`).

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/messenger/overview` | - | `200 {conversations: [ConversationView], rooms: [{communityId, name, topic, myRole, unreadCount, lastMessage, lastSender, lastMessageAt}], directUnread, roomUnread, notificationsUnread}` | `401` |
| POST | `/api/messenger/media?filename=` | raw file body (`Content-Type` image/jpeg, image/png, image/webp up to 5 MB; video/mp4, video/webm up to 25 MB) or multipart `file` | `200 {type, url, publicId, contentType, size}` (send `url` and `publicId` in the message) | `400`, `401`, `429` (20 uploads per 10 minutes), `500` (the file could not be saved). Stored on Cloudinary when configured, otherwise in the backend's local `./uploads` folder |
| GET | `/api/presence?userIds=1,2` | - | `200 [{userId, online, lastSeenAt}]` (no `userIds`: your conversation partners; max 100) | `400`, `401` |
| POST | `/api/presence/heartbeat` | `{kind: dm\|room, id}` or empty | `204` (polling fallback: online and which chat is open) | `401` |
| GET | `/api/messages/conversations/{id}/messages` | - | as before, with the new message fields | `400`, `401`, `404` |
| POST | `/api/messages/conversations/{id}/messages` | send body | `201 MessageView` | as before, plus `400` for bad sticker, media or reply |
| DELETE | `/api/messages/messages/{messageId}` | - | `200 MessageView` with `deleted: true` (own messages only) | `401`, `404` |
| PUT | `/api/messages/messages/{messageId}/reaction` | `{emoji}` | `200 MessageView` | `400`, `401`, `404` |
| GET | `/api/communities/{id}/chat/messages?afterId=&beforeId=&size=` | - | `200 {items: [RoomMessageView], hasOlder}` oldest first | `400`, `401`, `403`, `404` |
| POST | `/api/communities/{id}/chat/messages` | send body | `201 RoomMessageView` | `400`, `401`, `403`, `404`, `429` |
| DELETE | `/api/communities/{id}/chat/messages/{messageId}` | - | `200 RoomMessageView` (`deleted: true`; own messages only) | `401`, `403`, `404` |
| PUT | `/api/communities/{id}/chat/messages/{messageId}/reaction` | `{emoji}` | `200 RoomMessageView` | `400`, `401`, `403`, `404` |
| PATCH | `/api/communities/{id}/chat/read` | - | `200 {markedRead}` | `401`, `403`, `404` |
| GET | `/api/communities/{id}/chat/members` | - | `200 [{user: UserRef, role, online, lastSeenAt, me}]` | `401`, `403`, `404` |
| GET | `/api/notifications?page=&size=&unreadOnly=` | - | `200 {items: [{id, type: MESSAGE\|COMMUNITY_MESSAGE\|MENTION\|NEW_REPLY\|MEMBER_JOINED\|SYSTEM, title, body, link, count, read, createdAt}], page, size, totalElements, totalPages}` newest first, own only | `400`, `401` |
| GET | `/api/notifications/unread-count` | - | `200 {count}` | `401` |
| PATCH | `/api/notifications/{id}/read` | - | `200 NotificationView` | `401`, `404` (not yours) |
| PATCH | `/api/notifications/read-all` | - | `200 {updated}` | `401` |
| DELETE | `/api/notifications/{id}` | - | `204` | `401`, `404` (not yours) |

**STOMP** (`ws://<backend>/ws`, plain WebSocket): `CONNECT` with header `Authorization: Bearer <jwt>`. Subscribe to
`/user/queue/messages`, `/user/queue/notifications`, `/topic/presence` and `/topic/community.{id}` (members only).
Send to `/app/typing` `{kind, id, typing}`, `/app/viewing` `{kind, id}` and `/app/presence.heartbeat`. Every push
is `{type, data}` with `type` one of `dm.message`, `dm.update`, `dm.read`, `dm.typing`, `room.message`,
`room.update`, `room.typing`, `notification`, `presence`.
