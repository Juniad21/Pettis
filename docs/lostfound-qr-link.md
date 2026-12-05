# QR scan + Lost & Found link (Junaid)

Connects **Module 1, Smart Pet ID** (the QR tag on the collar) with **Module 2, Lost & Found**. When a pet has an
OPEN missing report, the public QR page says so loudly and lets the finder reach the owner in one tap. Every scan
and every finder message shows up on the missing report's **Activity** timeline, and the owner gets a gentle
reminder when a search goes quiet for 3 days.

The existing scan flow is not changed: `ScanService`, `PublicPetController`, `ScanAlert` and
`ScanAlertRepository` are untouched. Scan records are only **read**, through a new read-only repository.

## The flow

```
Collar QR tag
   │  (finder scans with a phone camera)
   ▼
/pet/<tag>  (existing public page, no login)
   ├─ existing: POST /api/public/pets/<tag>/scan ──> ScanService ──> scan_alerts + ntfy "scan alert"   (unchanged)
   └─ new: <LostFoundScanBanner> ──> GET /api/public/lost-found/by-tag/<tag>
         │
         ├─ pet NOT missing ─> one quiet link "Found this pet? Let the owner know"
         └─ pet MISSING ─────> red banner: photo, description, missing since, last seen area
                               quick actions: Call · Text (SMS) · WhatsApp · Send my location · I found this pet
                                     │
                                     ▼
              POST /api/public/lost-found/by-tag/<tag>/sighting  (honeypot, validation, rate limit)
                                     │
                                     ▼
                     LostFoundScanLinkService ──> pet_sightings (linked to the open report)
                                     │
                                     └─> NotificationService.send (ntfy) "Someone found Bruno!"
                                               (tap opens /lost-found/<id>#activity)
Owner
   ├─ /lost-found/<id> → Activity tab: report created, QR scans, finder messages ("New"), found
   ├─ "Mark as found" → "How was Bruno found?" → resolved as Found, the QR page goes back to normal
   └─ daily 09:00: LostFoundFollowUpScheduler → "No new sightings for Bruno in 3 days" + tips
```

## Pages and components

| Where | What |
| --- | --- |
| `/pet/<tag>` (public) | `LostFoundScanBanner` is rendered at the top of the existing page (one import + one element). If its request fails it renders nothing, so the scan flow is never blocked. |
| Bottom sheet | `LostFoundSightingSheet`: message (required, 500 chars), optional name / phone / email, "Share my location", hidden honeypot, privacy note, loading state, backend field errors, friendly 429, "Thank you. The owner has been notified." |
| Owner's pet card | `LostFoundPetStatus` (one import + one element in `PetCard.js`): a red **MISSING** pill (links to the open report through `/lost-found/pet/<petId>`) or a **Report missing** link to `/lost-found/new?type=MISSING&petId=<id>`. The missing ids are fetched **once per page** and shared by all cards. |
| `/lost-found/new?type=MISSING&petId=<id>` | Opens the form with Missing selected and the pet picked. |
| `/lost-found/<id>` (owner, MISSING) | Tabs **Details / Activity**. Activity: vertical timeline with icons, finder message with tap-to-call / mailto / "Open in Maps", "New" badge on unseen messages, "No activity for N days" tips box and **Send me a follow-up reminder now**. A resolved MISSING report reads **Found** (green), shows "Bruno was found after N days", and the button reads **Mark as found** / **Reopen**. A resolved FOUND report keeps "Resolved · Reunited". |

Quick actions (missing pet):

| Button | Shown when | Link |
| --- | --- | --- |
| Call owner | the page has an owner phone | `tel:+8801712345345` |
| Text owner | the page has an owner phone | `sms:+8801712345345?&body=Hi%2C%20I%20found%20Bruno.%20I'm%20here%3A%20https%3A%2F%2Fwww.google.com%2Fmaps%3Fq%3D...` (the map link only after location was allowed) |
| WhatsApp owner | the phone starts with `+` (no country code is guessed) | `https://wa.me/8801712345345?text=<same message, encoded>` |
| Send my location to the owner | always | asks for location, posts "I found your pet. My location is attached." with the coordinates. If location is denied, the message form opens instead. |
| I found this pet | always | opens the bottom sheet |

The owner phone comes from the page's existing public data (`GET /api/public/pets/<tag>`); no new owner data is
served. In preview mode (`?preview=1`) nothing is sent.

## Endpoints

Public (no login, already open in `SecurityConfig` under `/api/public/**`):

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/public/lost-found/by-tag/{tagCode}` | - | `200 {missing, reportId, petName, petPhotoUrl, description, missingSince, lastSeenLocationText}`; only `petName` when not missing; `Cache-Control: no-store` | `404` (generic "This pet tag was not found") |
| POST | `/api/public/lost-found/by-tag/{tagCode}/sighting` | `{message (1-500), finderName? (100), finderPhone? (30), finderEmail?, latitude?, longitude?, locationText? (200), website (honeypot, must be empty)}` | `201 {ok: true}`; a filled honeypot gets `202 {ok: true}` and nothing is saved | `400 {message, fieldErrors}`, `404`, `429` |

Owner (login required):

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/lost-found/reports/{id}/activity` | - | `200 [{type: REPORT_CREATED\|SCAN\|SIGHTING\|FOUND, at, locationText, latitude, longitude, finderName, finderPhone, finderEmail, message, seenByOwner, reason, daysMissing}]` newest first; marks sightings as seen | `401`, `404` (someone else's report) |
| GET | `/api/lost-found/pets/missing-ids` | - | `200 [petId, ...]` (own pets with an OPEN missing report) | `401` |
| GET | `/api/lost-found/pets/{petId}/open-missing-report` | - | `200 {reportId}` | `401`, `404` |
| POST | `/api/lost-found/follow-up/run?reportId=` | - | `200 {checked, sent, skipped, failed, message}`. Without `reportId`: the daily rules for the user's own reports. With `reportId`: that report's reminder now | `401`, `404`, `429` (a reminder less than a minute ago) |
| PATCH | `/api/lost-found/reports/{id}/resolved` (extended) | `{resolved, reason?: FOUND_VIA_QR_SCAN\|FOUND_OTHER_WAY\|NO_LONGER_MISSING, note? (300)}` | `200 PetReportResponse` (now also `resolvedReason`, `resolvedNote`, `daysMissing`) | `400`, `401`, `404` |

Rules:

- **Default reason.** Resolving a MISSING report without a reason gives `FOUND_VIA_QR_SCAN` when the pet's tag was
  scanned, or a finder wrote in, after the report was created; otherwise `FOUND_OTHER_WAY`. Reopening clears
  `resolvedAt`, the reason and the note. A scan alone never resolves a report: only the owner does.
- **One open missing report per pet.** Creating (or reopening, or editing into) a second OPEN MISSING report for the
  same pet returns `400 "This pet already has an open missing report (report #12)"` on the `petId` field.
- Only the pet's owner's report counts for the QR page: a report by another user naming the same pet id is ignored.

## Data

New table `pet_sightings` (created by `ddl-auto=update`):

| Column | Type | Notes |
| --- | --- | --- |
| id | bigint identity | |
| pet_id | bigint, not null | plain column (no foreign key), like `pet_reports.pet_id` |
| report_id | bigint | the pet's OPEN missing report at the time, else null |
| tag_code | varchar(40), not null | |
| finder_name / finder_phone / finder_email | varchar(100 / 30 / 150) | optional |
| message | varchar(500), not null | plain text, control characters removed |
| latitude / longitude | double | both or neither |
| location_text | varchar(200) | optional |
| client_ip_hash | varchar(64) | SHA-256 of `lostfound.ip-salt` + IP, for rate limiting only |
| seen_by_owner | boolean, not null, default false | set when the owner opens the Activity tab |
| created_at | timestamptz, not null | |

Indexes: `idx_pet_sightings_pet_created (pet_id, created_at)`, `idx_pet_sightings_report (report_id)`.

New nullable columns on `pet_reports` (existing rows keep working): `last_follow_up_at` (timestamptz),
`resolved_reason` (varchar(20)), `resolved_note` (varchar(300)).

## 3-day follow-up

`LostFoundFollowUpScheduler` runs at `lostfound.followup.cron` (default `0 0 9 * * *`) in `app.timezone`, the same
way as the Stage 2 `ReminderScheduler`. An OPEN MISSING report gets one ntfy reminder when:

1. it was created at least `lostfound.followup.days` (default 3) days ago,
2. its latest activity (creation, the pet's latest scan, the pet's latest sighting) is at least that old, and
3. `lastFollowUpAt` is empty or at least that old.

The reminder ("No new sightings for Bruno in 4 days") lists short tips (share the report, call shelters and vets,
posters, search at dawn/dusk) and the Open-Meteo search-conditions label (GOOD / CAUTION / POOR) when the weather
service has it. Weather failures are silent. `lastFollowUpAt` is set only when ntfy accepted the message, through a
one-column update that never touches the owner's edits. Resolved reports are never reminded, and one failure never
stops the others.

## Privacy and abuse protection

- The public status returns nothing the QR page does not already show, plus the open report's photo, description,
  date and area. No owner email, no report contact details, no coordinates of the owner.
- Sightings: hidden honeypot (filled: `202`, nothing saved, so bots learn nothing), length limits on every field,
  phone and email format checks, coordinates both-or-none and in range, control characters and bidi overrides
  stripped, all text stored and shown as plain text (React escapes it; ntfy sends it as plain text).
- Rate limit in memory: at most **5 sightings per tag per client** and **20 per client** per hour (`429` with a
  friendly message). The client is identified by the first `X-Forwarded-For` value (Cloudflare tunnel), otherwise
  the socket address. The raw IP is never stored: only `SHA-256(salt | ip)`. Set `LOSTFOUND_IP_SALT` in `.env`.
- The ntfy alert contains the message, the area and a plain Google Maps link, but not the finder's phone or email
  (those stay in the app). Nothing logs a phone number, an email or an IP.
- A notification failure is logged as a warning and never fails the finder's request.
- Activity, resolving and the follow-up run are owner-only: someone else's report is `404`.

## Configuration

```
# application.properties (appended)
lostfound.followup.cron=${LOSTFOUND_FOLLOWUP_CRON:0 0 9 * * *}
lostfound.followup.days=${LOSTFOUND_FOLLOWUP_DAYS:3}
lostfound.ip-salt=${LOSTFOUND_IP_SALT:change-me-in-env}
```

## Tests

- Backend: `backend/src/test/java/com/pettis/LostFoundScanLinkUnitTests.java`, plain JUnit with in-memory fake
  repositories, a fake ntfy and a fake Open-Meteo. Run with `mvn test`.
- Frontend helpers (WhatsApp only for `+` numbers, SMS body encoding, one-tap location falling back to the form):
  `node --test frontend/tests` (Node 22+).

## Manual test script

1. **Quiet banner.** Log in, create a pet (or use one), click **View public page**. Under the header there is only a
   small "Found this pet? Let the owner know" link. The pet card on the dashboard shows **Report missing**.
2. **Report missing.** On the dashboard pet card tap **Report missing**. The form opens with Missing selected and
   the pet picked. Fill in the area and publish. Back on the dashboard the card shows a red **MISSING** pill that
   opens the report. Creating a second missing report for the same pet shows "This pet already has an open
   missing report (report #n)".
3. **Phone scan.** Start the tunnel and open `https://<tunnel>/pet/<TAG>` on a phone (or scan the QR). The red
   "<Name> has been reported MISSING" banner shows the photo, description, date and area, with Call / Text /
   (WhatsApp if the phone starts with +) / Send my location / I found this pet. The usual scan alert still arrives.
4. **One-tap location.** Tap **Send my location to the owner** and allow location. The page shows "Thank you. The
   owner has been notified." and the owner's phone gets "Someone found <Name>!" with a map link. Open the report:
   the **Activity** tab shows the scan and the message with a "New" badge. Deny location on a second phone: the
   message form opens instead.
5. **Follow-up.** On the Activity tab tap **Send me a follow-up reminder now**: an ntfy reminder with tips arrives.
   Tapping again within a minute says a reminder was just sent.
6. **Found.** Tap **Mark as found**, pick a reason (or none) and save. The report reads **Found** and "<Name> was
   found after N days". Reload the QR page: the red banner is gone, only the quiet link remains, and the pet card
   shows **Report missing** again.
7. **Database.** In the Supabase Table Editor open `pet_sightings`: one row per message, `report_id` set while the
   report was open, `client_ip_hash` is a 64-character hash (no IP), `seen_by_owner` true after step 4.
