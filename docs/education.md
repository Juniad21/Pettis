# Stage 4: Education Hub (Multilingual Educational Resources)

Owner: Pronoy Paul. A learning hub where pet owners read practical pet-care guides in **English, Bangla (বাংলা) or
Hindi (हिन्दी)**, filter them by topic and pet type, watch related YouTube videos and save favourites.

Both Google APIs are **optional**. With no keys the hub still works fully: 12 built-in guides in English and Bangla,
search, filters and bookmarks. Hindi then shows the English text with a note, and "Related videos" shows a
"Search on YouTube" link instead of thumbnails.

## Data flow

```
Browser (/education, /education/[id])
   │  JWT
   ▼
/api/education  (EducationController, login required)
   ▼
EducationService ──► education_resources / education_translations / education_bookmarks (PostgreSQL)
   │
   ├─► TranslationService ──► Google Cloud Translation API v2   (only when no stored translation exists)
   └─► YoutubeService     ──► YouTube Data API v3 search        (cached in memory for 1 hour)
```

How a guide is served in a language (`GET /resources/{id}?lang=`):

1. The requested language is the guide's original language: return the original (`source: ORIGINAL`).
2. A row exists in `education_translations` for (guide, language): return it (`MANUAL` or `API`).
3. `TRANSLATE_API_KEY` is set: translate title, summary and content in one call, **store** the result as an `API`
   row, return it. The next reader gets step 2, so each guide is paid for only once per language.
4. Otherwise, or if Google fails for any reason: return the original with `source: FALLBACK`, `translated: false`
   and a `note` explaining why. Never a 500.

Lists (`GET /resources`, `GET /bookmarks`) only use stored translations; they never call Google, so browsing is free.
The search matches the title and summary in the requested language (when translated) and in the original language.

Related videos (`GET /videos`): the search text is the guide's `videoQuery`, or its title plus species. YouTube is
called with `type=video`, `safeSearch=strict`, `maxResults=6` and `relevanceLanguage=<lang>`. Successful results
are cached for 1 hour per (query, language). On any failure (no key, quota, bad key, network) the response has
`videos: []`, `available: false` and a short `message`; `searchUrl` always links to the same search on youtube.com.

API keys are sent only in the `X-Goog-Api-Key` header. They are never put in a URL, logged, or returned.

## Endpoints

All under `/api/education`, login required. `lang` is `en`, `bn` or `hi` (default `en`); anything else is `400`.

| Method | Path | Params / body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/status` | - | `200 {youtubeConfigured, translateConfigured}` | `401` |
| GET | `/languages` | - | `200 [{code, name, nativeName}]` | `401` |
| GET | `/categories` | - | `200 [{value, label}]` | `401` |
| GET | `/resources` | `category?, species?, lang?, q?` (q max 100) | `200 [ResourceSummary]` | `400`, `401` |
| GET | `/resources/{id}` | `lang?` | `200 ResourceDetail` | `400`, `401`, `404` |
| GET | `/videos` | `resourceId` or `q` (max 100), `lang?` | `200 {query, configured, available, videos[], searchUrl, message}` | `400`, `401`, `404` |
| GET | `/bookmarks` | `lang?` | `200 [ResourceSummary]` (the caller's own, newest first) | `400`, `401` |
| POST | `/bookmarks/{resourceId}` | - | `200 {resourceId, bookmarked: true}` (idempotent) | `401`, `404` |
| DELETE | `/bookmarks/{resourceId}` | - | `200 {resourceId, bookmarked: false}` (idempotent) | `401`, `404` |

- `ResourceSummary`: `{id, title, summary, category, species, lang, translated, bookmarked}`. `lang` is the language
  the title and summary are shown in.
- `ResourceDetail`: `{id, title, summary, content, category, species, originalLanguage, requestedLang, lang, source,
  translated, note, videoQuery, bookmarked, createdAt}`. `source` is `ORIGINAL`, `MANUAL`, `API` or `FALLBACK`.
- `video`: `{videoId, title, channelTitle, thumbnailUrl, watchUrl}`.
- Categories: `FEEDING, TRAINING, GROOMING, HEALTH, SAFETY, BEHAVIOUR, FIRST_AID`. `species=All` (or empty) means
  no filter; guides whose species is `All` match every species filter.
- Errors use the usual `{"message": "...", "fieldErrors": {}}` body.

## Tables

Created by `spring.jpa.hibernate.ddl-auto=update` on first start.

**education_resources**: `id`, `title` (160), `summary` (400), `content` (TEXT), `category` (enum name),
`species` (30, e.g. Dog, Cat, Rabbit or All), `language` (original language code, default `en`),
`video_query` (100, optional), `created_at`.

**education_translations**: `id`, `resource_id` (plain column, no foreign key), `lang` (`en`/`bn`/`hi`), `title`,
`summary`, `content` (TEXT), `source` (`MANUAL` or `API`), `created_at`. Unique on (`resource_id`, `lang`).

**education_bookmarks**: `id`, `user_id` (foreign key to `users`, cascades on delete), `resource_id` (plain column),
`created_at`. Unique on (`user_id`, `resource_id`). Every query filters by the logged-in user.

## Built-in content

`EducationSeeder` inserts 12 guides (with a hand-written Bangla translation each) on startup **only when
`education_resources` is empty**, so restarting never duplicates them. Topics: dog and cat feeding, dog and cat
grooming, two first-aid guides (poisoning, heatstroke), two safety guides (toxic foods, fireworks/festivals), puppy
house-training, cat body language, when to see a vet, and rabbit care. The text has no medicine doses, and the
first-aid guides tell owners to contact a vet immediately.

The content is general information and should be **reviewed by a vet and a native Bangla speaker before
publishing** (see the comment in `EducationSeedData.java`). To edit it after the first start, change the rows in
Supabase, or empty the three tables' guide rows and restart to re-seed.

## Setting the API keys

Put the keys in `backend/.env` (never commit it), then restart the backend:

```
YOUTUBE_API_KEY=your-youtube-key
TRANSLATE_API_KEY=your-translate-key
```

1. Open the Google Cloud Console, create or pick a project.
2. **YouTube**: APIs & Services → Library → enable **YouTube Data API v3**. Credentials → Create credentials →
   API key. Restrict the key to "YouTube Data API v3".
3. **Translation**: enable **Cloud Translation API** (the project needs a billing account, even for the free tier).
   Create another API key restricted to "Cloud Translation API".
4. The backend calls Google from the server, so do not add an HTTP-referrer restriction to either key.
5. `GET /api/education/status` shows `youtubeConfigured` / `translateConfigured` as `true` once the keys are read.

Free quota to expect (check Google's current pricing pages, these change):

- **YouTube Data API**: 10,000 units per day by default; one search costs 100 units, so about **100 searches a
  day**. The 1-hour cache means opening the same guide again does not cost anything.
- **Cloud Translation (Basic, v2)**: the first **500,000 characters per month** are free. A built-in guide (title, summary and content) is about
  850-1,150 characters, so translating all 12 guides into Hindi once costs roughly 12,000 characters. Each guide is
  translated only once per language because the result is stored in `education_translations`.

## Tests

`backend/src/test/java/com/pettis/EducationUnitTests.java` (plain JUnit, in-memory fakes, a local fake HTTP server;
nothing reaches Google): YouTube and Translation response parsing, the 1-hour cache, key kept out of URLs and
messages, list filtering by category, species and search, stored translation / English fallback / failing API,
translation stored once, bookmark idempotency and per-user scoping, 404s, invalid language, and seed content rules.
