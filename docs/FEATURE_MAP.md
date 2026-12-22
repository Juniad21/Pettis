# Feature map

Where to find the code of each Pettis feature. Every feature has one backend package and one frontend folder with the
same name, so you can open both and see everything that belongs together.

| Feature | Owner | Backend package | Frontend folder |
|---------|-------|-----------------|-----------------|
| [Smart Pet ID and scan alerts](#smart-pet-id-and-scan-alerts) | Junaid | `com.pettis.petid` | `features/petid` |
| [Vaccinations and reminders](#vaccinations-and-reminders) | Zarif | `com.pettis.vaccinations` | `features/vaccinations` |
| [Health Records](#health-records) | Anik | `com.pettis.healthrecords` | `features/healthrecords` |
| [AI Pet Assistant](#ai-pet-assistant) | Moune | `com.pettis.assistant` | `features/assistant` |
| [Education Hub](#education-hub) | Pronoy | `com.pettis.education` | `features/education` |
| [Lost and Found](#lost-and-found) | Junaid | `com.pettis.lostfound` | `features/lostfound` |
| [Nearby Services](#nearby-services) | Anik | `com.pettis.nearby` | `features/nearby` |
| [Emergency SOS](#emergency-sos) | Zarif | `com.pettis.sos` | `features/sos` |
| [Communities](#communities) | Moune | `com.pettis.communities` | `features/communities` |
| [Pet Posts](#pet-posts) | Pronoy | `com.pettis.posts` | `features/posts` |
| [Messages and group chat](#messages-and-group-chat) | Moune | `com.pettis.messaging` | `features/messaging` |
| [Tele-Vet](#tele-vet) | Junaid | `com.pettis.televet` | `features/televet` |
| [Pet Adoption](#pet-adoption) | Junaid | `com.pettis.adoption` | `features/adoption` |
| [Services and Bookings](#services-and-bookings) | Zarif | `com.pettis.bookings` | `features/bookings` |
| [Pet Transport](#pet-transport) | Zarif | `com.pettis.transport` | `features/transport` |
| [Marketplace](#marketplace) | Anik | `com.pettis.marketplace` | `features/marketplace` |
| [Smart Refill](#smart-refill) | Anik | `com.pettis.refill` | `features/refill` |
| [Blood Donors](#blood-donors) | Pronoy | `com.pettis.blooddonors` | `features/blooddonors` |
| [Volunteers, Rescue and Foster](#volunteers-rescue-and-foster) | Pronoy | `com.pettis.rescue` | `features/rescue` |
| [AI Pet Images](#ai-pet-images) | Moune | `com.pettis.aistudio` | `features/aistudio` |
| [Games and Challenges](#games-and-challenges) | Moune | `com.pettis.play` | `features/play` |
| [Notifications](#notifications) | Shared | `com.pettis.notifications` | `features/notifications` |
| [Accounts and login](#accounts-and-login) | Shared | `com.pettis.auth` | `features/auth` |
| Welcome page (`/home`) | Shared | none | `features/home` |
| Shared code | Shared | `com.pettis.common` | `components/`, `components/ui`, `lib` |
| Demo data | Shared | `com.pettis.demo` | none |

Backend packages are in `backend/src/main/java/com/pettis/`. Frontend folders are in `frontend/src/`.

## How a feature is laid out

Backend, `com.pettis.<feature>`:

| Folder | What is in it |
|--------|---------------|
| `controller` | The REST endpoints |
| `service` | The rules: who may do what, scores, scheduled jobs |
| `repository` | Database queries |
| `model` | Tables and their fixed values |
| `dto` | The shape of requests and answers |
| `exception` | Field errors of this feature |
| `external` | Calls to outside services |

Frontend, `features/<feature>`:

| Folder | What is in it |
|--------|---------------|
| `components` | Pages (names end in `Page`) and the parts they use |
| `api` | Helpers that call our own backend |
| `hooks` | Shared state and live data |
| `utils` | Labels, limits and form checks |
| `external` | Calls to outside services |

A folder exists only when the feature needs it. The files in `frontend/src/app` only decide the web address and load
the page from `features`. Lines that start with `// ===== IMPORTANT:` mark ownership checks, limits, outside calls,
scores, money, notifications and scheduled jobs.

## Features

### Smart Pet ID and scan alerts

- **Owner:** Junaid
- **Backend:** `com.pettis.petid`
- **Frontend:** `frontend/src/features/petid`
- **Pages:** `/dashboard`, `/pets/new`, `/pets/[id]/edit`, `/pet/[tagCode]`
- **Tables:** `pets`, `scan_alerts`
- **External services:** ntfy and email through notifications, Cloudinary through common
- **Endpoints:**
  - `/api/alerts` GET
  - `/api/alerts/{id}/status` PATCH
  - `/api/dashboard/summary` GET
  - `/api/notifications/test` POST
  - `/api/pets` GET, POST
  - `/api/pets/{id}` GET, PUT, DELETE
  - `/api/pets/photo` POST
  - `/api/public/pets/{tagCode}` GET
  - `/api/public/pets/{tagCode}/scan` POST
  - `/api/public/pets/{tagCode}/location` POST
  - `/api/public/pets/{tagCode}/qr` GET

### Vaccinations and reminders

- **Owner:** Zarif
- **Backend:** `com.pettis.vaccinations`
- **Frontend:** `frontend/src/features/vaccinations`
- **Pages:** `/vaccinations`, `/vaccinations/new`, `/vaccinations/[id]/edit`
- **Tables:** `vaccinations`
- **External services:** Email through notifications
- **Endpoints:**
  - `/api/vaccinations` GET, POST
  - `/api/vaccinations/upcoming` GET
  - `/api/vaccinations/email-status` GET
  - `/api/vaccinations/{id}` GET, PUT, DELETE
  - `/api/vaccinations/certificate` POST
  - `/api/vaccinations/{id}/send-reminder` POST
  - `/api/vaccinations/reminders/run` POST

### Health Records

- **Owner:** Anik
- **Backend:** `com.pettis.healthrecords`
- **Frontend:** `frontend/src/features/healthrecords`
- **Pages:** `/health-records`, `/health-records/new`, `/health-records/[id]/edit`
- **Tables:** `health_records`
- **External services:** Cloudinary through common
- **Endpoints:**
  - `/api/health-records` GET, POST
  - `/api/health-records/summary` GET
  - `/api/health-records/{id}` GET, PUT, DELETE
  - `/api/health-records/{id}/follow-up-done` PATCH
  - `/api/health-records/attachment` POST

### AI Pet Assistant

- **Owner:** Moune
- **Backend:** `com.pettis.assistant`
- **Frontend:** `frontend/src/features/assistant`
- **Pages:** `/assistant`
- **Tables:** `chat_messages`
- **External services:** Google Gemini
- **Endpoints:**
  - `/api/assistant/status` GET
  - `/api/assistant/history` GET, DELETE
  - `/api/assistant/chat` POST

### Education Hub

- **Owner:** Pronoy
- **Backend:** `com.pettis.education`
- **Frontend:** `frontend/src/features/education`
- **Pages:** `/education`, `/education/[id]`
- **Tables:** `education_bookmarks`, `education_resources`, `education_translations`
- **External services:** YouTube Data API, Google Cloud Translation
- **Endpoints:**
  - `/api/education/status` GET
  - `/api/education/languages` GET
  - `/api/education/categories` GET
  - `/api/education/resources` GET
  - `/api/education/resources/{id}` GET
  - `/api/education/videos` GET
  - `/api/education/bookmarks` GET
  - `/api/education/bookmarks/{resourceId}` POST, DELETE

### Lost and Found

- **Owner:** Junaid
- **Backend:** `com.pettis.lostfound`
- **Frontend:** `frontend/src/features/lostfound`
- **Pages:** `/lost-found`, `/lost-found/new`, `/lost-found/compare`, `/lost-found/[id]`, `/lost-found/[id]/edit`, `/lost-found/pet/[petId]`
- **Tables:** `pet_reports`, `pet_sightings`
- **External services:** Open-Meteo (weather), Google Maps links
- **Endpoints:**
  - `/api/public/lost-found/by-tag/{tagCode}` GET
  - `/api/public/lost-found/by-tag/{tagCode}/sighting` POST
  - `/api/lost-found/reports/{id}/activity` GET
  - `/api/lost-found/pets/missing-ids` GET
  - `/api/lost-found/pets/{petId}/open-missing-report` GET
  - `/api/lost-found/follow-up/run` POST
  - `/api/lost-found/reports` GET, POST
  - `/api/lost-found/reports/mine` GET
  - `/api/lost-found/reports/{id}` GET, PUT, DELETE
  - `/api/lost-found/reports/{id}/resolved` PATCH
  - `/api/lost-found/reports/{id}/matches` GET
  - `/api/lost-found/compare` GET
  - `/api/lost-found/reports/{id}/weather` GET
  - `/api/lost-found/weather` GET
  - `/api/lost-found/photo` POST

### Nearby Services

- **Owner:** Anik
- **Backend:** `com.pettis.nearby`
- **Frontend:** `frontend/src/features/nearby`
- **Pages:** `/nearby`
- **Tables:** `nearby_real_places`, `nearby_sample_places`, `nearby_saved_places`
- **External services:** Google Places, Google Maps, OpenStreetMap (Overpass, Nominatim)
- **Endpoints:**
  - `/api/nearby/status` GET
  - `/api/nearby/places` GET
  - `/api/nearby/places/{placeId}` GET
  - `/api/nearby/favorites` GET, POST
  - `/api/nearby/favorites/{placeId}` DELETE

### Emergency SOS

- **Owner:** Zarif
- **Backend:** `com.pettis.sos`
- **Frontend:** `frontend/src/features/sos`
- **Pages:** `/sos`, `/sos/new`, `/sos/[id]`, `/sos/[id]/edit`, `/sos/board`, `/sos/board/[id]`, `/sos/my-offers`
- **Tables:** `sos_offers`, `sos_requests`
- **External services:** OpenStreetMap map, Google Maps links
- **Endpoints:**
  - `/api/sos/board` GET
  - `/api/sos/board/{id}` GET
  - `/api/sos/my-offers` GET
  - `/api/sos/{id}/offers` POST
  - `/api/sos/{id}/offers/{offerId}` DELETE
  - `/api/sos/{id}/offers/{offerId}/accept` POST
  - `/api/sos/{id}/thank-you` PATCH
  - `/api/sos` GET, POST
  - `/api/sos/summary` GET
  - `/api/sos/{id}` GET, PUT, DELETE
  - `/api/sos/{id}/status` PATCH

### Communities

- **Owner:** Moune
- **Backend:** `com.pettis.communities`
- **Frontend:** `frontend/src/features/communities`
- **Pages:** `/communities`, `/communities/[id]`, `/communities/threads/[threadId]`
- **Tables:** `communities`, `community_members`, `community_posts`, `community_threads`
- **External services:** none
- **Endpoints:**
  - `/api/communities` GET, POST
  - `/api/communities/{id}` GET, DELETE
  - `/api/communities/{id}/join` POST
  - `/api/communities/{id}/leave` DELETE
  - `/api/communities/{id}/members` GET
  - `/api/communities/{id}/members/{userId}/role` PATCH
  - `/api/communities/{id}/threads` GET, POST
  - `/api/threads/{threadId}` GET
  - `/api/threads/{threadId}/posts` POST
  - `/api/posts/{postId}` PUT, DELETE
  - `/api/threads/{threadId}/pin` PATCH
  - `/api/threads/{threadId}/lock` PATCH

### Pet Posts

- **Owner:** Pronoy
- **Backend:** `com.pettis.posts`
- **Frontend:** `frontend/src/features/posts`
- **Pages:** `/posts`, `/posts/new`, `/posts/[id]`, `/posts/[id]/edit`
- **Tables:** `pet_posts`, `post_comments`, `post_likes`, `post_media`, `post_reports`, `post_saves`
- **External services:** Cloudinary
- **Endpoints:**
  - `/api/pet-posts` GET, POST
  - `/api/pet-posts/mine` GET
  - `/api/pet-posts/saved` GET
  - `/api/pet-posts/{id}` GET, PUT, DELETE
  - `/api/pet-posts/media` POST
  - `/api/pet-posts/{id}/like` POST
  - `/api/pet-posts/{id}/save` POST
  - `/api/pet-posts/{id}/report` POST
  - `/api/pet-posts/{id}/comments` GET, POST
  - `/api/pet-posts/comments/{commentId}` PUT, DELETE

### Messages and group chat

- **Owner:** Moune
- **Backend:** `com.pettis.messaging`
- **Frontend:** `frontend/src/features/messaging`
- **Pages:** `/communities/messages`
- **Tables:** `community_chat_messages`, `community_chat_reads`, `direct_conversations`, `direct_messages`, `message_reactions`, `user_blocks`, `user_presence`
- **External services:** Cloudinary (chat photos and videos)
- **Endpoints:**
  - `/api/communities/{id}/chat/messages` GET, POST
  - `/api/communities/{id}/chat/messages/{messageId}` DELETE
  - `/api/communities/{id}/chat/messages/{messageId}/reaction` PUT
  - `/api/communities/{id}/chat/read` PATCH
  - `/api/communities/{id}/chat/members` GET
  - `/api/messages/conversations` GET, POST
  - `/api/messages/conversations/{id}/messages` GET, POST
  - `/api/messages/conversations/{id}/read` PATCH
  - `/api/messages/unread-count` GET
  - `/api/messages/users` GET
  - `/api/messages/block/{userId}` POST, DELETE
  - `/api/messages/messages/{messageId}` DELETE
  - `/api/messages/messages/{messageId}/reaction` PUT
  - `/api/messenger/overview` GET
  - `/api/messenger/media` POST
  - `/api/presence` GET
  - `/api/presence/heartbeat` POST

### Tele-Vet

- **Owner:** Junaid
- **Backend:** `com.pettis.televet`
- **Frontend:** `frontend/src/features/televet`
- **Pages:** `/vets`, `/vets/[id]`, `/vet/dashboard`, `/vet/profile`, `/consultations`, `/consultations/[id]`
- **Tables:** `consultations`, `consultation_messages`, `consultation_ratings`, `vet_profiles`
- **External services:** Cloudinary through common
- **Endpoints:**
  - `/api/consultations` POST, GET
  - `/api/consultations/{id}` GET
  - `/api/consultations/{id}/cancel` PATCH
  - `/api/consultations/{id}/rating` POST
  - `/api/consultations/{id}/accept` PATCH
  - `/api/consultations/{id}/decline` PATCH
  - `/api/consultations/{id}/complete` PATCH
  - `/api/consultations/{id}/meeting-link` PATCH
  - `/api/consultations/{id}/pet` GET
  - `/api/consultations/{id}/messages` GET, POST
  - `/api/consultations/{id}/photo` POST
  - `/api/consultations/{id}/read` PATCH
  - `/api/vets` GET
  - `/api/vets/{vetUserId}` GET
  - `/api/vet/profile` GET, PUT

### Pet Adoption

- **Owner:** Junaid
- **Backend:** `com.pettis.adoption`
- **Frontend:** `frontend/src/features/adoption`
- **Pages:** `/adoption`, `/adoption/new`, `/adoption/mine`, `/adoption/[id]`, `/adoption/[id]/edit`
- **Tables:** `adoption_listings`, `adoption_requests`
- **External services:** Cloudinary through common
- **Endpoints:**
  - `/api/adoption/listings` GET, POST
  - `/api/adoption/listings/{id}` GET, PUT, DELETE
  - `/api/adoption/listings/{id}/withdraw` PATCH
  - `/api/adoption/photo` POST
  - `/api/adoption/mine` GET
  - `/api/adoption/listings/{id}/requests` POST, GET
  - `/api/adoption/requests/{id}/accept` PATCH
  - `/api/adoption/requests/{id}/decline` PATCH
  - `/api/adoption/requests/{id}/cancel` PATCH

### Services and Bookings

- **Owner:** Zarif
- **Backend:** `com.pettis.bookings`
- **Frontend:** `frontend/src/features/bookings`
- **Pages:** `/services`, `/services/[id]`, `/bookings`, `/provider/dashboard`, `/provider/bookings`
- **Tables:** `bookings`, `provider_reviews`, `service_offerings`, `service_providers`
- **External services:** none
- **Endpoints:**
  - `/api/bookings` POST, GET
  - `/api/bookings/{id}` GET
  - `/api/bookings/{id}/cancel` PATCH
  - `/api/bookings/{id}/review` POST
  - `/api/bookings/{id}/confirm` PATCH
  - `/api/bookings/{id}/decline` PATCH
  - `/api/bookings/{id}/complete` PATCH
  - `/api/provider/profile` GET, PUT
  - `/api/provider/photo` POST
  - `/api/provider/offerings` GET, POST
  - `/api/provider/offerings/{id}` PUT, DELETE
  - `/api/services/providers` GET
  - `/api/services/providers/{id}` GET

### Pet Transport

- **Owner:** Zarif
- **Backend:** `com.pettis.transport`
- **Frontend:** `frontend/src/features/transport`
- **Pages:** `/transport`, `/transport/[id]`, `/provider/transport`
- **Tables:** `transport_requests`
- **External services:** none
- **Endpoints:**
  - `/api/transport` POST
  - `/api/transport/mine` GET
  - `/api/transport/board` GET
  - `/api/transport/accepted` GET
  - `/api/transport/{id}` GET
  - `/api/transport/{id}/cancel` PATCH
  - `/api/transport/{id}/complete` PATCH
  - `/api/transport/{id}/accept` PATCH

### Marketplace

- **Owner:** Anik
- **Backend:** `com.pettis.marketplace`
- **Frontend:** `frontend/src/features/marketplace`
- **Pages:** `/marketplace`, `/marketplace/[id]`, `/cart`, `/orders`, `/orders/[id]`
- **Tables:** `cart_items`, `order_lines`, `products`, `shop_orders`
- **External services:** none
- **Endpoints:**
  - `/api/shop/products` GET
  - `/api/shop/products/{id}` GET
  - `/api/shop/categories` GET
  - `/api/shop/recommended` GET
  - `/api/shop/cart` GET, DELETE
  - `/api/shop/cart/{productId}` PUT
  - `/api/shop/orders` POST, GET
  - `/api/shop/orders/{id}` GET
  - `/api/shop/orders/{id}/cancel` PATCH
  - `/api/shop/orders/{id}/advance` PATCH

### Smart Refill

- **Owner:** Anik
- **Backend:** `com.pettis.refill`
- **Frontend:** `frontend/src/features/refill`
- **Pages:** `/refills`
- **Tables:** `refill_history`, `refill_plans`
- **External services:** none
- **Endpoints:**
  - `/api/shop/refills` POST, GET
  - `/api/shop/refills/{id}` PUT, DELETE
  - `/api/shop/refills/{id}/pause` PATCH
  - `/api/shop/refills/{id}/resume` PATCH
  - `/api/shop/refills/{id}/reorder` POST
  - `/api/shop/refills/bulk-reorder` POST

### Blood Donors

- **Owner:** Pronoy
- **Backend:** `com.pettis.blooddonors`
- **Frontend:** `frontend/src/features/blooddonors`
- **Pages:** `/blood`, `/blood/board`, `/blood/donate`, `/blood/requests`, `/blood/requests/new`
- **Tables:** `blood_donor_profiles`, `blood_requests`, `blood_responses`
- **External services:** none
- **Endpoints:**
  - `/api/blood/donors` POST
  - `/api/blood/donors/mine` GET
  - `/api/blood/donors/search` GET
  - `/api/blood/donors/{id}` PUT, DELETE
  - `/api/blood/donors/{id}/availability` PATCH
  - `/api/blood/donors/{id}/donated` PATCH
  - `/api/blood/donors/{id}/invite` POST
  - `/api/blood/requests` POST
  - `/api/blood/requests/mine` GET
  - `/api/blood/requests/{id}` GET
  - `/api/blood/requests/{id}/fulfil` PATCH
  - `/api/blood/requests/{id}/cancel` PATCH
  - `/api/blood/requests/{id}/respond` POST
  - `/api/blood/board` GET
  - `/api/blood/responses/mine` GET
  - `/api/blood/responses/{id}/withdraw` PATCH
  - `/api/blood/responses/{id}/accept` PATCH
  - `/api/blood/responses/{id}/decline` PATCH

### Volunteers, Rescue and Foster

- **Owner:** Pronoy
- **Backend:** `com.pettis.rescue`
- **Frontend:** `frontend/src/features/rescue`
- **Pages:** `/rescue`, `/foster`, `/foster/new`, `/foster/[id]`, `/volunteer/dashboard`, `/volunteer/scan`, `/volunteer/cases`, `/volunteer/cases/[id]`
- **Tables:** `foster_offers`, `foster_requests`, `pet_rescue_consents`, `rescue_access_logs`, `rescue_cases`, `rescue_updates`, `volunteer_profiles`, `volunteer_profile_skills`
- **External services:** none
- **Endpoints:**
  - `/api/foster/requests` POST
  - `/api/foster/board` GET
  - `/api/foster/requests/mine` GET
  - `/api/foster/requests/{id}` GET
  - `/api/foster/requests/{id}/offer` POST
  - `/api/foster/offers/{id}/accept` PATCH
  - `/api/foster/offers/{id}/decline` PATCH
  - `/api/foster/offers/{id}/withdraw` PATCH
  - `/api/foster/requests/{id}/complete` PATCH
  - `/api/foster/requests/{id}/cancel` PATCH
  - `/api/rescue/stray` POST
  - `/api/rescue/cases/mine` GET
  - `/api/rescue/cases/{id}` GET
  - `/api/rescue/consents` GET
  - `/api/rescue/consents/{petId}` PATCH
  - `/api/rescue/access-log` GET
  - `/api/volunteer/profile` GET, PUT
  - `/api/volunteer/status` PATCH
  - `/api/volunteer/stats` GET
  - `/api/volunteer/sos-board` GET
  - `/api/volunteer/sos/{sosId}/case` POST
  - `/api/volunteer/scan` POST
  - `/api/volunteer/scan/{accessId}/notify-owner` POST
  - `/api/volunteer/scan/{accessId}/case` POST
  - `/api/volunteer/cases` GET
  - `/api/volunteer/cases/{id}` GET
  - `/api/volunteer/cases/{id}/claim` POST
  - `/api/volunteer/cases/{id}/updates` POST
  - `/api/volunteer/cases/{id}/release` POST

### AI Pet Images

- **Owner:** Moune
- **Backend:** `com.pettis.aistudio`
- **Frontend:** `frontend/src/features/aistudio`
- **Pages:** `/ai-studio`
- **Tables:** `ai_images`
- **External services:** Google Gemini (pictures; when the key has no image quota a free text model draws it, `GeminiDrawingService`), Cloudinary through common
- **Endpoints:**
  - `/api/ai-studio/styles` GET
  - `/api/ai-studio/quota` GET
  - `/api/ai-studio/images` POST, GET
  - `/api/ai-studio/images/{id}` GET, DELETE

### Games and Challenges

- **Owner:** Moune
- **Backend:** `com.pettis.play`
- **Frontend:** `frontend/src/features/play`
- **Pages:** `/play`, `/play/challenges`, `/play/leaderboard`, `/play/memory`, `/play/trivia`
- **Tables:** `challenges`, `challenge_checkins`, `game_sessions`, `player_badges`, `player_profiles`, `trivia_questions`
- **External services:** none
- **Endpoints:**
  - `/api/play/trivia/start` POST
  - `/api/play/trivia/{sessionId}/submit` POST
  - `/api/play/memory/start` POST
  - `/api/play/memory/{sessionId}/submit` POST
  - `/api/play/challenges` GET
  - `/api/play/challenges/{id}/checkin` POST
  - `/api/play/me` GET
  - `/api/play/me/leaderboard` PATCH
  - `/api/play/history` GET
  - `/api/play/leaderboard` GET

### Notifications

- **Owner:** Shared
- **Backend:** `com.pettis.notifications`
- **Frontend:** `frontend/src/features/notifications`
- **Pages:** `/notifications`
- **Tables:** `notifications`
- **External services:** SMTP mail server, Brevo / Resend / SendGrid (email), ntfy (phone push)
- **Endpoints:**
  - `/api/notifications` GET
  - `/api/notifications/unread-count` GET
  - `/api/notifications/{id}/read` PATCH
  - `/api/notifications/read-all` PATCH
  - `/api/notifications/{id}` DELETE

### Accounts and login

- **Owner:** Shared
- **Backend:** `com.pettis.auth`
- **Frontend:** `frontend/src/features/auth`
- **Pages:** `/login`, `/register`, `/settings`
- **Tables:** `users`
- **External services:** none
- **Endpoints:**
  - `/api/auth/register` POST
  - `/api/auth/login` POST
  - `/api/auth/me` GET
  - `/api/auth/me/settings` PATCH

## Shared code

| Place | What is in it |
|-------|---------------|
| `com.pettis.common.config` | Settings, public addresses, cross-origin rules, WebSocket |
| `com.pettis.common.security` | Login tokens for requests and live connections |
| `com.pettis.common.exception` | The shared error format |
| `com.pettis.common.notifications` | `NotificationCenter`: one call does the bell, the phone push and the email |
| `com.pettis.common.ratelimit` | Limits on how often a user may do something |
| `com.pettis.common.storage` | Upload folder, photo checks and photo addresses |
| `com.pettis.common.external` | Cloudinary uploads |
| `com.pettis.demo` | Demo rows for every feature, see [demo-data.md](demo-data.md) |
| `frontend/src/components` | The frame of every page. `nav/menuConfig.js` is the whole menu, `nav/AppShell.js` puts the top bar, left bar and tabs together |
| `frontend/src/components/ui` | Buttons, cards, dialogs, pictures, maps and other building blocks |
| `frontend/src/lib` | API client, login state, photo, date and link helpers |

## Adding something new

1. Put it in the package and folder of its feature. Use `common`, `components/ui` or `lib` only when two features need it.
2. Build links with `PublicLinks` (backend) or `lib/siteUrl.js` (frontend), never by hand.
3. Show photos with `SafeImage` and dates with `DateTimeBadge`.
4. Send notifications through `NotificationCenter`.
