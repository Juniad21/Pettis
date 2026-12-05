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
