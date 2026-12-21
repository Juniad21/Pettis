# Emergency SOS Requests (Module 2, Moinuddin)

Pet owners submit emergency SOS requests with the pet's information, the incident location and the type of help
needed. The page is `/sos` ("SOS" in the top navigation). Login is required. SOS is its own feature and is not
connected to Lost & Found.

## What it does

- **New SOS request** (`/sos/new`): choose the pet, the type of help (radio cards with icons), the urgency
  (or "Automatic"), describe what happened, give the incident address, an optional landmark, and a contact phone
  and name. "Use my current location" fills latitude and longitude from the browser; if permission is denied the
  page says so politely and the address is still enough. A small Leaflet + OpenStreetMap map (no key, loaded the
  same way as the Nearby map) lets you click to place or move the pin. The map is optional.
- **Confirmation**: right after sending, the page shows what was recorded, a **first-aid tip** for the type of
  help (general guidance, not a diagnosis), a "Find nearby vets" link to `/nearby` and a "Call" link that opens
  the phone dialer, with a note that the app does not replace calling a vet. The Nearby page does not read
  `lat`/`lng` query parameters, so the link is a plain `/nearby`.
- **List** (`/sos`): summary counts (active x/3, open, acknowledged, resolved), status filter tabs with counts,
  cards with urgency badge, status, type, pet name, address and time, an empty state, and a red
  "New SOS request" button (disabled at the limit).
- **Details** (`/sos/{id}`): every field, the pet snapshot, the map pin and a Google Maps link, the first-aid tip,
  status buttons (Acknowledge / Mark resolved / Cancel request) with an optional note, "Edit" while OPEN and
  "Delete from history" once resolved or cancelled.
- **Push alert**: a request with urgency `CRITICAL` sends an ntfy notification to the owner's own topic (the same
  `NotificationService` the QR scan alerts use) as a record that the SOS was saved. A failed notification is
  logged and never blocks saving.

## Community SOS Board

Every SOS request is also visible to the other logged-in users on the **Community board** (`/sos/board`), so
someone nearby can offer to help. Tabs at the top of every SOS page switch between **My requests** (`/sos`),
**Community board** (with a badge counting the open requests on it) and **My offers** (`/sos/my-offers`).

- **Board** (`/sos/board`): other users' requests (never your own): OPEN requests for 48 hours after they are
  sent, and ACKNOWLEDGED ones until they are closed. Most urgent first, then newest. Cards show the urgency
  (red, orange or yellow), the type icon, pet name and species, the approximate area, the time and the number
  of offers. Filters for type and urgency, a Refresh button, automatic refresh every 30 seconds, paging.
- **Board detail** (`/sos/board/{id}`): the public version, the first-aid tip, **I can help** (an optional message
  and ETA in minutes) and **Withdraw my offer** while it is pending. Once the owner accepts, the helper sees the
  exact address, landmark, contact name, phone (a `tel:` link) and a map link. The page refreshes every 30
  seconds while the request is active, so acceptance shows up without reloading.
- **Owner's request page** (`/sos/{id}`): an **Offers of help** section (helper's first name, message, ETA,
  time) with **Accept** per pending offer (checked every 30 seconds), then "Help is on the way from <first
  name>" with the helper's message and ETA. Resolve and Cancel work as before. After RESOLVED the owner can leave
  a short **thank-you note**, shown on the request (also to the helper).
- **My offers** (`/sos/my-offers`): the requests you offered to help with and each offer's status (waiting,
  accepted, not needed, withdrawn), with Withdraw for pending ones.

### Offer rules

| Rule | Answer |
| --- | --- |
| Offering on your own request | `400` "You cannot offer help on your own SOS request" |
| Offering when the request is not OPEN, or OPEN but older than 48 hours | `409` (or `404` if it is no longer visible to you) |
| A second active (PENDING or ACCEPTED) offer from the same helper on the same request | `409`; after withdrawing you may offer again |
| More than 10 offers per user per hour | `429` (in-memory sliding window, like the Nearby search limit) |
| Accepting | Owner only (anyone else: `404`). Only a PENDING offer, while the request is OPEN or ACKNOWLEDGED and has no responder yet: the request becomes ACKNOWLEDGED with the helper as responder, the offer ACCEPTED and every other PENDING offer DECLINED |
| Withdrawing | Only your own PENDING offer (someone else's: `404`; accepted, declined or already withdrawn: `409`) |
| Resolving or cancelling | As before; PENDING offers become DECLINED and the request leaves the board |
| Thank-you note | Owner only, only once RESOLVED (`409` before), max 300 characters |

### Privacy

| Who | Sees |
| --- | --- |
| Anyone logged in (board) | type, urgency, status, description, pet snapshot, the owner's **first name**, the **approximate area** and coordinates **rounded to 2 decimals** (about 1 km), time, number of offers, "help on the way" |
| A helper whose offer is pending, declined or withdrawn | the same board version (plus their own offer) |
| The accepted responder, while the request is ACKNOWLEDGED | additionally the exact address, coordinates, landmark, contact name and phone. Hidden again once the request is resolved or cancelled |
| The owner | everything, plus every offer (helper's **first name**, message, ETA, time) |

- The approximate area is the address cut to its last two comma-separated parts (only the last part when the
  address has one or two), with any part that contains a digit (house, flat, road or postal numbers) dropped:
  "House 12, Road 5, Dhanmondi, Dhaka" becomes "Dhanmondi, Dhaka". If nothing is left it says "Area not
  shared". It is stored in `approx_area` on every save, and the board search runs on that column, so a search
  for the exact address finds nothing.
- The board never returns the phone, email, contact name, landmark, exact address or exact coordinates. A
  request someone may not see is a `404`, as everywhere else in Pettis.
- The form reminds the owner that the description is public and the address is private.
- Push notifications (ntfy, the existing `NotificationService`, each call in try/catch so a failure never blocks
  the action): the owner gets "Pettis: help offered" when someone offers, the helper gets "Pettis: your help
  was accepted" when accepted. ntfy topics can be read by anyone who knows them, so these messages never contain
  an address or a phone number.

## Rules

| Rule | Where |
| --- | --- |
| The pet must be one of yours, otherwise `404 Pet not found` | `SosService.create` via `PetService.find` |
| Another user's request is `404 SOS request not found` for get, edit, status and delete | `SosRequestRepository.findByIdAndOwner` |
| At most **3 active** (OPEN or ACKNOWLEDGED) requests per owner: `409` "You already have 3 active SOS requests. Resolve or cancel one before sending a new one." | `SosService.create` |
| Urgency left out: `CRITICAL` for poisoning, accident or trauma, breathing or collapse; `HIGH` for emergency vet and injury; `MEDIUM` for rescue and other | `SosService.defaultUrgency` |
| Contact name left out: the account's full name | `SosService.apply` |
| Latitude -90..90, longitude -180..180, and both or neither | DTO + `SosService.validate` |
| Phone: digits, spaces, `+ - ( ) .`, 6-30 characters, at least 6 digits | DTO + `SosService.validate` |
| Edit only while OPEN (`409` otherwise). The pet cannot change after sending | `SosService.update` |
| Delete only RESOLVED or CANCELLED (`409` otherwise) | `SosService.delete` |

### Status flow

```
            ┌──────────────► ACKNOWLEDGED ──┬──► RESOLVED   (final, sets resolvedAt)
  OPEN ─────┤                               └──► CANCELLED  (final)
            ├──────────────► RESOLVED
            └──────────────► CANCELLED
```

Any other change (back to OPEN, out of a final status, or to the same status) returns `409`.

## Tables

`sos_requests` (created by Hibernate, `ddl-auto=update`; reference DDL in
[sql/sos_requests_schema.sql](sql/sos_requests_schema.sql), example rows in
[sql/sos_requests_seed.sql](sql/sos_requests_seed.sql)).

| Column | Notes |
| --- | --- |
| `id` | identity |
| `owner_id` | FK `users`, `ON DELETE CASCADE` |
| `pet_id` | FK `pets`, `ON DELETE CASCADE` |
| `pet_name`, `species`, `breed`, `age_years` | pet snapshot copied when the request is sent |
| `assistance_type` | `EMERGENCY_VET`, `INJURY_FIRST_AID`, `POISONING`, `ACCIDENT_OR_TRAUMA`, `BREATHING_OR_COLLAPSE`, `RESCUE_OR_TRANSPORT`, `OTHER` |
| `urgency` | `CRITICAL`, `HIGH`, `MEDIUM` |
| `description` | required, max 1000 |
| `incident_address` | required, max 300 |
| `latitude`, `longitude` | optional |
| `landmark` | optional, max 150 |
| `contact_phone`, `contact_name` | required (name defaults to the owner's name) |
| `status` | `OPEN` (default), `ACKNOWLEDGED`, `RESOLVED`, `CANCELLED` |
| `responder_note` | optional, max 500, set with a status change |
| `created_at`, `updated_at`, `resolved_at` | timestamps (UTC) |
| `responding_user_id` | board: FK `users`, `ON DELETE SET NULL`, the accepted helper |
| `accepted_at`, `thank_you_note` (300), `approx_area` (120) | board: nullable, so older rows keep working |

`sos_offers` (board; DDL and the RLS statement in [sql/sos_board_schema.sql](sql/sos_board_schema.sql)):
`id`, `sos_request_id` (FK, `ON DELETE CASCADE`), `helper_id` (FK `users`, `ON DELETE CASCADE`), `message` (300),
`eta_minutes`, `status` (`PENDING`, `ACCEPTED`, `DECLINED`, `WITHDRAWN`), `created_at`.

## Endpoints

All under `/api/sos`, all need `Authorization: Bearer <JWT>`. Errors use the usual body
`{"message": "...", "fieldErrors": {"field": "..."}}`.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| POST | `/api/sos` | `{petId, assistanceType, urgency?, description, incidentAddress, latitude?, longitude?, landmark?, contactPhone, contactName?}` | `201 SosResponse` | `400`, `401`, `404` (pet), `409` (limit) |
| GET | `/api/sos?status=` | - | `200 [SosResponse]` newest first | `400` (unknown status), `401` |
| GET | `/api/sos/summary` | - | `200 {total, active, maxActive, canCreate, countsByStatus, countsByAssistanceType}` | `401` |
| GET | `/api/sos/{id}` | - | `200 SosResponse` | `401`, `404` |
| PUT | `/api/sos/{id}` | as POST without `petId` | `200 SosResponse` | `400`, `401`, `404`, `409` (not OPEN) |
| PATCH | `/api/sos/{id}/status` | `{status, responderNote?}` | `200 SosResponse` | `400`, `401`, `404`, `409` (transition) |
| DELETE | `/api/sos/{id}` | - | `204` | `401`, `404`, `409` (still active) |
| GET | `/api/sos/board?type=&urgency=&status=&q=&page=&size=` | - | `200 {items: [SosBoardItem], page, size, totalElements, totalPages}` | `400`, `401` |
| GET | `/api/sos/board/{id}` | - | `200 SosBoardDetail` | `401`, `404` |
| POST | `/api/sos/{id}/offers` | `{message?, etaMinutes?}` | `201 {offer, request}` | `400`, `401`, `404`, `409`, `429` |
| DELETE | `/api/sos/{id}/offers/{offerId}` | - | `200 SosOfferView` (withdrawn) | `401`, `404`, `409` |
| POST | `/api/sos/{id}/offers/{offerId}/accept` | - | `200 SosResponse` | `401`, `404`, `409` |
| GET | `/api/sos/my-offers` | - | `200 [{offer, request}]` | `401` |
| PATCH | `/api/sos/{id}/thank-you` | `{note}` | `200 SosResponse` | `400`, `401`, `404`, `409` |

`SosResponse` (the owner's view) also has, additively: `publicArea`, `offers` (single-request answers; `null`
in the list), `pendingOffersCount`, `responderFirstName`, `acceptedOffer`, `acceptedAt`, `canAcceptOffers`,
`thankYouNote`.

`SosResponse`:

```json
{
  "id": 7, "petId": 3, "petName": "Bruno", "species": "Dog", "breed": "Labrador", "ageYears": 4,
  "petPhotoUrl": "https://res.cloudinary.com/.../bruno.jpg",
  "assistanceType": "POISONING", "urgency": "CRITICAL", "status": "OPEN",
  "description": "Ate a chocolate bar 20 minutes ago, now vomiting.",
  "incidentAddress": "House 12, Road 5, Dhanmondi, Dhaka", "latitude": 23.7461, "longitude": 90.3742,
  "landmark": "Opposite the mosque", "contactPhone": "+880 1711-111111", "contactName": "Junaid Rahman",
  "responderNote": null,
  "firstAidTip": "General guidance only, not a diagnosis. Move your pet away from the source ...",
  "allowedNextStatuses": ["ACKNOWLEDGED", "RESOLVED", "CANCELLED"], "editable": true, "deletable": false,
  "createdAt": "2026-12-06T10:15:30Z", "updatedAt": "2026-12-06T10:15:30Z", "resolvedAt": null
}
```

## Code

| Layer | Files |
| --- | --- |
| Model | `sos/model/SosRequest.java`, `SosAssistanceType.java`, `SosStatus.java`, `SosUrgency.java` |
| Repository | `sos/repository/SosRequestRepository.java` (join fetch of the pet, owner-scoped) |
| DTOs | `sos/dto/SosDtos.java` |
| Service | `sos/service/SosService.java` (rules, first-aid tips, summary, ntfy) |
| Controller | `sos/controller/SosController.java` (controller-local handlers for field errors and bad `?status=`) |
| Board | `sos/model/SosOffer.java`, `SosOfferStatus.java`, `sos/repository/SosOfferRepository.java`, `sos/dto/SosBoardDtos.java`, `sos/service/SosBoardService.java`, `SosPrivacy.java`, `SosOfferRateLimiter.java`, `sos/controller/SosBoardController.java` |
| Tests | `SosUnitTests.java` (35) and `SosBoardUnitTests.java` (33), plain JUnit over the shared in-memory fakes in `SosFakes.java` |
| Frontend | `app/(app)/sos/layout.js` (tabs), `page.js`, `new/page.js`, `[id]/page.js`, `[id]/edit/page.js`, `board/page.js`, `board/[id]/page.js`, `my-offers/page.js`, `features/sos/components/*`, `features/sos/utils/sosFormat.js` |

No new configuration or keys. ntfy uses the existing `NTFY_ENABLED` / `NTFY_BASE_URL` settings.

## How to test by hand

1. Start the backend; the `sos_requests` table appears in Supabase (Table Editor).
2. Log in, open **SOS**, click **New SOS request**. Choose a pet, "Poisoning", leave urgency on Automatic, fill
   the description, address and phone, click **Use my current location** (try "Block" once to see the polite
   message), click the map to move the pin, send.
3. The confirmation shows the first-aid tip and the two quick links. Because the urgency became Critical, your
   ntfy topic receives "Pettis SOS recorded".
4. Back on the list the card shows the Critical badge and Open status; the counts at the top update.
5. Open it, **Acknowledge** (with a note), then **Mark resolved**. The buttons disappear and **Delete from
   history** appears.
6. Create three requests and keep them open; the fourth shows the limit message (and the list button is disabled).
7. Log in as another user and open `/sos/<id of the first user's request>` (or call `GET /api/sos/<id>`): 404.

### Board, by hand (two accounts)

1. User A sends an SOS. User B opens **Community board**: the card shows the area ("Dhanmondi, Dhaka"), A's first
   name and no phone or exact address. In the browser's network tab, `GET /api/sos/board` contains neither.
2. User A opens the board: A's own request is not there. Calling `POST /api/sos/<id>/offers` as A returns `400`.
3. B clicks **I can help**, adds a message and ETA. A's request page shows the offer within 30 seconds (or with
   Refresh), and A's ntfy topic gets "Pettis: help offered".
4. A clicks **Accept**. A sees "Help is on the way from B". B's board page (within 30 seconds) shows the exact
   address, the phone as a `tel:` link and a map link; B's ntfy topic gets "Pettis: your help was accepted".
5. A clicks **Mark resolved** and leaves a thank-you note. The request leaves the board; B still finds it under
   **My offers** (accepted) with the note, but no longer the address or phone.

