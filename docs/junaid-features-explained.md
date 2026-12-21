# Junaid's Features in Pettis: A Simple Study Guide

**What this covers:** Module 1 (Smart Pet ID with Scan Alerts), Module 2 (Lost & Found) and the link between them (QR scan of a missing pet).
**Branch read:** `feature/2-lost-found` (latest commit `0ef4978`). Every code excerpt below is copied from this branch, with its file path and line numbers.
**Newer layout:** the code has since been grouped by feature. The paths and line numbers below belong to that older commit; see [FEATURE_MAP.md](FEATURE_MAP.md) for where each file is now.
**Secrets:** no `.env` file was opened. Configuration is shown by variable **name** only (for example `DB_URL`, `CLOUDINARY_API_SECRET`, `NTFY_BASE_URL`), never by value.

---

## How to read this guide

The guide has six parts. Read them in order the first time.

| Part | What you learn |
| --- | --- |
| A | The big picture: maps of how each feature connects, and the MVC table |
| B | The frontend (what the user sees) and every important button's request |
| C | The backend, layer by layer, plus Cloudinary, QR, ntfy and Open-Meteo |
| D | The database (PostgreSQL on Supabase), the tables, and how rows are made |
| E | Three full stories, step by step |
| F | Cheat sheet, glossary and 20 likely teacher questions with answers |

### Words you need first (short definitions)

| Word | Simple meaning |
| --- | --- |
| **Frontend** | The part that runs in the browser. Here: **Next.js** (a React framework) in the `frontend/` folder. |
| **Backend** | The server program. Here: **Spring Boot** (a Java framework) in the `backend/` folder. |
| **HTTP request** | A message the browser sends to the server, like "GET me the list of pets". |
| **Endpoint** | One address on the server that answers one kind of request, for example `GET /api/pets`. |
| **HTTP method (verb)** | The type of request: **GET** = read, **POST** = create, **PUT** = replace/update the whole thing, **PATCH** = change one part (for example only the status), **DELETE** = remove. |
| **JSON** | The text format used to send data, like `{"name": "Luna", "ageYears": 3}`. |
| **Controller** | A Java class that receives HTTP requests and decides which service method to call. |
| **Service** | A Java class with the business rules ("only the owner can edit", "max 20 open reports"). |
| **Repository** | A Java interface that talks to the database. Spring writes the SQL for us. |
| **Entity** | A Java class that is one database table. One object = one row. |
| **DTO** (Data Transfer Object) | A small class that describes exactly what goes in or out of an endpoint. It is not the table itself. |
| **ORM** (Object Relational Mapping) | A tool that turns Java objects into table rows and back, so we rarely write SQL. Here: **JPA** with **Hibernate**. |
| **JWT** (JSON Web Token) | A signed "ticket" the server gives you at login. The browser sends it with every request to prove who you are. |
| **API** (external) | Another company's server we call: **Cloudinary** (photos), **ntfy** (push alerts), **Open-Meteo** (weather). |

---

# PART A: THE BIG PICTURE

## A1. The general shape of every request

Every feature in this project follows the same path. Learn this once and you understand all of them.

```text
Browser page (Next.js page or component)
   -> api() helper in frontend/src/lib/api.js   (adds the JWT, turns the object into JSON)
   -> HTTP request (method + URL), e.g. POST http://<backend>/api/pets
   -> JwtAuthFilter + SecurityConfig             (who is this? is this URL allowed?)
   -> Controller method                          (reads the URL, the JSON, checks @Valid rules)
   -> Service method                             (business rules)
   -> Repository method                          (Spring Data writes the SQL)
   -> PostgreSQL table on Supabase               (the row is read or saved)
   <- the Service turns the Entity into a response DTO
   <- the Controller returns it, Spring turns it into JSON
   <- api() parses the JSON (or throws ApiError with {message, fieldErrors})
   <- the page puts the result into React state, and the screen updates
```

## A2. Connection map: Module 1, Smart Pet ID with Scan Alerts

```text
OWNER (logged in)
  dashboard page  frontend/src/app/(app)/dashboard/page.js
     -> api('/api/pets')                  GET    -> PetController.list   -> PetService.list   -> PetRepository.findByOwnerOrderByCreatedAtDesc -> table pets
     -> api('/api/alerts?limit=10')       GET    -> AlertController.recent -> ScanService.recent -> ScanAlertRepository.findRecentByOwner -> table scan_alerts (+ pets)
     -> api('/api/dashboard/summary')     GET    -> AlertController.summary -> ScanService.summary -> count queries on pets and scan_alerts
     -> api('/api/pets/{id}')             DELETE -> PetController.delete -> PetService.delete -> PetRepository.delete -> rows removed from scan_alerts, then pets
     -> api('/api/alerts/{id}/status')    PATCH  -> AlertController.updateStatus -> ScanService.updateStatus -> scan_alerts.status
     -> <img src=".../api/public/pets/{tag}/qr">  GET -> PublicPetController.qr -> QrCodeService.generatePng (ZXing) -> PNG image

  create / edit pages  frontend/src/app/(app)/pets/new/page.js, pets/[id]/edit/page.js  (both use components/PetForm.js)
     -> api('/api/pets/photo')  POST multipart -> PetController.uploadPhoto -> PhotoStorageService.store
                                                  -> Cloudinary  POST https://api.cloudinary.com/v1_1/{cloud}/image/upload  (signed)
                                                  -> (fallback) local folder UPLOAD_DIR, served at /uploads/**
     -> api('/api/pets')        POST JSON      -> PetController.create -> PetService.create (makes tag code PET-XXXXXX) -> PetRepository.save -> INSERT pets
     -> api('/api/pets/{id}')   PUT  JSON      -> PetController.update -> PetService.update -> PetRepository.save -> UPDATE pets

STRANGER (no login) scans the QR with a phone
  phone camera opens  FRONTEND_URL/pet/{tagCode}  = frontend/src/app/pet/[tagCode]/page.js
     -> api('/api/public/pets/{tag}', {auth:false})          GET  -> PublicPetController.info -> ScanService.publicInfo -> PetRepository.findByTagCodeWithOwner
     -> api('/api/public/pets/{tag}/scan', POST, auth:false)      -> PublicPetController.scan -> ScanService.recordScan
                                                                     -> INSERT scan_alerts
                                                                     -> NotificationService.send -> ntfy  POST {NTFY_BASE_URL}/{owner's ntfyTopic}
                                                                     -> owner's phone shows "Pettis scan alert"
     -> "Share my location" -> POST /api/public/pets/{tag}/location -> ScanService.attachLocation -> UPDATE scan_alerts (lat, lng) + second ntfy alert
```

## A3. Connection map: Module 2, Lost & Found

```text
LOGGED-IN USER
  board         frontend/src/app/(app)/lost-found/page.js
     -> api('/api/lost-found/reports?type=&q=&species=&status=&page=&size=[&nearLat&nearLng&radiusKm&sort]')  GET
            -> PetReportController.search -> PetReportService.search -> PetReportRepository.findAll(Specification, Pageable) -> table pet_reports
     -> api('/api/lost-found/reports/mine')  GET -> PetReportService.mine -> PetReportRepository.findMine

  new / edit    frontend/src/app/(app)/lost-found/new/page.js, [id]/edit/page.js  (both use components/lostfound/PetReportForm.js)
     -> api('/api/lost-found/photo')        POST multipart -> PetReportPhotoService.upload -> PhotoStorageService.store -> Cloudinary
     -> api('/api/lost-found/weather?lat&lng')  GET -> LostFoundWeatherService.forCoordinates -> Open-Meteo forecast
     -> api('/api/lost-found/reports')      POST -> PetReportService.create -> INSERT pet_reports
     -> api('/api/lost-found/reports/{id}') PUT  -> PetReportService.update -> UPDATE pet_reports

  detail        frontend/src/app/(app)/lost-found/[id]/page.js
     -> GET /api/lost-found/reports/{id}          -> PetReportService.get        -> findByIdWithReporter
     -> GET /api/lost-found/reports/{id}/weather  -> LostFoundWeatherService.forReport -> Open-Meteo (geocoding if no coordinates)
     -> GET /api/lost-found/reports/{id}/matches  -> PetReportService.findMatches -> findMatchCandidates + scoreMatch
     -> PATCH /api/lost-found/reports/{id}/resolved -> LostFoundScanLinkService.resolve -> PetReportService.setResolved
     -> DELETE /api/lost-found/reports/{id}       -> PetReportService.delete

  compare       frontend/src/app/(app)/lost-found/compare/page.js
     -> GET /api/lost-found/compare?ids=1,2[,3]   -> PetReportService.compare -> compareFields

  Side connection: Open-Meteo  https://api.open-meteo.com/v1/forecast  and  https://geocoding-api.open-meteo.com/v1/search  (no key)
```

## A4. Connection map: the link between Module 1 and Module 2 (present in this branch)

The link **is present** in this branch (commits `819e93c`, `a881e0a`, `a22966c`, `8905f42`).

```text
Owner's pet card (components/PetCard.js) -> LostFoundPetStatus -> GET /api/lost-found/pets/missing-ids
     -> shows "MISSING" badge (links to /lost-found/pet/{petId} -> GET /api/lost-found/pets/{petId}/open-missing-report)
     -> or "Report missing" link (/lost-found/new?type=MISSING&petId={id})

Stranger scans the QR -> /pet/{tagCode}
     -> (Module 1, unchanged) GET info + POST scan -> scan_alerts row + ntfy "scan alert"
     -> LostFoundScanBanner -> GET /api/public/lost-found/by-tag/{tag}  -> LostFoundScanLinkService.missingStatusByTag
            missing=true  -> red "MISSING" banner (photo, description, missing since, last seen area) + Call / Text / WhatsApp / Send my location / I found this pet
            missing=false -> small link "Found this pet? Let the owner know"
     -> LostFoundSightingSheet -> POST /api/public/lost-found/by-tag/{tag}/sighting
            -> LostFoundScanLinkService.submitSighting -> honeypot -> validate -> rate limit -> INSERT pet_sightings
            -> ntfy "Someone found {pet}!" with click link FRONTEND_URL/lost-found/{reportId}#activity

Owner opens the report's Activity tab (components/lostfound/LostFoundActivityTab.js)
     -> GET /api/lost-found/reports/{id}/activity -> LostFoundScanLinkService.activity
            reads scan_alerts (through the read-only LostFoundScanReadRepository) + pet_sightings -> one timeline
     -> "Send me a follow-up reminder now" -> POST /api/lost-found/follow-up/run?reportId={id}
Daily job LostFoundFollowUpScheduler (09:00 by default) -> ntfy "No new sightings for {pet} in N days"
```

## A5. MVC mapping for this project

**MVC** means Model, View, Controller: a way to split a program into "data", "screens" and "logic that connects them".

| MVC part | In Pettis (Junaid's features) |
| --- | --- |
| **Model** (the data) | Entities in `backend/src/main/java/com/pettis/model/`: `User`, `Pet`, `ScanAlert`, `PetReport`, `PetSighting` (+ enums `AlertStatus`, `PetReportType`, `PetReportStatus`, `PetReportSize`, `PetReportGender`, `LostFoundResolvedReason`). Tables: `users`, `pets`, `scan_alerts`, `pet_reports`, `pet_sightings`. The repositories in `repository/` belong here too (they load and save the Model). |
| **View** (the screens) | Next.js pages in `frontend/src/app/` and components in `frontend/src/components/`. Example: `pet/[tagCode]/page.js`, `PetForm.js`, `ScanAlertsPanel.js`, `lostfound/PetReportForm.js`. The backend only sends JSON; the View is 100% in the frontend. |
| **Controller** (the logic) | Spring controllers in `controller/` (`PetController`, `PublicPetController`, `AlertController`, `PetReportController`, `LostFoundPublicController`, `LostFoundScanLinkController`) **and** the service layer behind them in `service/` (`PetService`, `ScanService`, `PetReportService`, `LostFoundScanLinkService`, ...). |

The DTOs in `dto/` are the "envelopes" that travel between View and Controller.

---

# PART B: THE FRONTEND (the View)

## B1. Pages and components

### Module 1

| Route (what you type in the browser) | File | Login? | What it shows |
| --- | --- | --- | --- |
| `/dashboard` | `frontend/src/app/(app)/dashboard/page.js` | yes | Stats, "My Pet IDs" list, scan alerts panel |
| `/pets/new` | `frontend/src/app/(app)/pets/new/page.js` | yes | Create form (`PetForm`) |
| `/pets/{id}/edit` | `frontend/src/app/(app)/pets/[id]/edit/page.js` | yes | Edit form (`PetForm` with `initial`) |
| `/pet/{tagCode}` | `frontend/src/app/pet/[tagCode]/page.js` | **no** | Public page a finder sees after scanning |

Components: `components/PetForm.js` (form + live tag preview), `components/PetCard.js` (one pet with QR), `components/ScanAlertsPanel.js` (recent scans), `components/NotificationCard.js` (ntfy subscribe info), `components/PetAvatar.js`, `components/StatCard.js`.

### Module 2

| Route | File | What it shows |
| --- | --- | --- |
| `/lost-found` | `frontend/src/app/(app)/lost-found/page.js` | Board: tabs, search, filters, near me, compare picker |
| `/lost-found/new` | `frontend/src/app/(app)/lost-found/new/page.js` | New report (`PetReportForm`) |
| `/lost-found/{id}` | `frontend/src/app/(app)/lost-found/[id]/page.js` | Detail, contact, weather, matches, Activity tab |
| `/lost-found/{id}/edit` | `frontend/src/app/(app)/lost-found/[id]/edit/page.js` | Edit report |
| `/lost-found/compare?ids=1,2` | `frontend/src/app/(app)/lost-found/compare/page.js` | Side-by-side table (`CompareTable`) |
| `/lost-found/pet/{petId}` | `frontend/src/app/(app)/lost-found/pet/[petId]/page.js` | Jumps from a pet's MISSING badge to its open report |

All Lost & Found pages are inside `(app)`, so they need login. Components are in `frontend/src/components/lostfound/`: `PetReportForm`, `PetReportCard`, `CompareTable`, `MatchList`, `WeatherAdviceCard`, `LostFoundActivityTab`, `LostFoundResolveDialog`, `LostFoundScanBanner`, `LostFoundSightingSheet`, `LostFoundPetStatus`, `MissingBadge`, `ReportPetLink`. Helpers: `frontend/src/lib/lostFoundFormat.js`, `frontend/src/lib/lostFoundLinks.js`.

The navbar entries come from `frontend/src/components/navItems.js` ("Pet ID" -> `/dashboard`, "Lost & Found" -> `/lost-found`).

## B2. The api() helper: one function for every request

**File:** `frontend/src/lib/api.js` (lines 30-41)

```js
export async function api(path, { method = 'GET', body, auth = true } = {}) {
  const headers = {};
  const token = getToken();
  if (auth && token) headers.Authorization = `Bearer ${token}`;

  let payload;
  if (body instanceof FormData) {
    payload = body;
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    payload = JSON.stringify(body);
  }
```

- Line 30: `api(path, options)` is the only way pages talk to the backend. The default method is GET, and `auth` is true unless a page says `auth: false`.
- Lines 32-33: **this is where the JWT is attached.** It reads the token from the browser and adds the header `Authorization: Bearer <token>`.
- Lines 36-37: if the body is `FormData` (a file upload), it is sent as it is (multipart).
- Lines 38-40: otherwise the JavaScript object is turned into JSON text, with the header `Content-Type: application/json`.

**File:** `frontend/src/lib/api.js` (lines 50-63)

```js
  if (res.status === 401 && auth && token) {
    clearToken();
    if (typeof window !== 'undefined') window.location.href = '/login';
  }

  if (res.status === 204) return null;

  const text = await res.text();
  const data = text ? safeJson(text) : null;

  if (!res.ok) {
    throw new ApiError(data?.message || `Request failed (${res.status})`, res.status, data?.fieldErrors || {});
  }
  return data;
```

- Lines 50-53: 401 means "not logged in / token expired". The token is removed and the user goes to `/login`.
- Line 55: 204 "No Content" (for example after DELETE) returns `null`.
- Lines 60-62: **this is how backend errors reach the screen.** The backend always answers errors as `{ "message": "...", "fieldErrors": { "name": "Pet name is required" } }`. `api()` throws an `ApiError` that carries `message`, `status` and `fieldErrors`. Pages catch it and show the text.
- Line 63: success returns the parsed JSON.

The base URL comes from line 1: `API_URL = process.env.NEXT_PUBLIC_API_URL ?? 'http://localhost:8080'` (variable name `NEXT_PUBLIC_API_URL`).

## B3. How a logged-in page knows who the user is

1. At login, the backend returns `{ token, user }`.
2. The token is saved in the browser's **localStorage** (a small storage box that stays after refresh) under the key `pettis_token` (`api.js` line 2 and `setToken`).
3. `AuthContext` (a React "context", which means a value every page can read) keeps the current `user` in memory.

**File:** `frontend/src/lib/AuthContext.js` (lines 15-28)

```js
    async function restore() {
      if (!getToken()) {
        setLoading(false);
        return;
      }
      try {
        const me = await api('/api/auth/me');
        if (!cancelled) setUser(me);
      } catch {
        clearToken();
      } finally {
        if (!cancelled) setLoading(false);
      }
    }
```

- When any page loads, `restore()` runs once.
- No token: nobody is logged in.
- With a token: it calls `GET /api/auth/me` (the JWT is attached by `api()`), and the backend answers with the user (name, email, ntfy topic). That user goes into state.
- If the token is bad, it is deleted.

**File:** `frontend/src/lib/AuthContext.js` (lines 35-39)

```js
  const login = useCallback(async (email, password) => {
    const res = await api('/api/auth/login', { method: 'POST', body: { email, password }, auth: false });
    setToken(res.token);
    setUser(res.user);
  }, []);
```

- Login is a POST with email and password, sent **without** a token (`auth: false`). The answer's token is stored and the user is set.

**File:** `frontend/src/app/(app)/layout.js` (lines 14-18)

```js
  useEffect(() => {
    if (!loading && !user) router.replace('/login');
  }, [user, loading, router]);

  if (loading || !user) return <Spinner full />;
```

- Every page inside the `(app)` folder uses this layout. If there is no user, it sends you to `/login`. This is the "protected area".
- The public pet page `/pet/[tagCode]` is **outside** `(app)`, so it has no such check.

## B4. Module 1 frontend actions

### B4.1 Loading the pet list (and alerts and summary)

**File:** `frontend/src/app/(app)/dashboard/page.js` (lines 21-32)

```js
  const load = useCallback(async () => {
    try {
      const [p, a, s] = await Promise.all([
        api('/api/pets'),
        api('/api/alerts?limit=10'),
        api('/api/dashboard/summary'),
      ]);
      setPets(p);
      setAlerts(a);
      setSummary(s);
      setError('');
    } catch (e) {
```

- Three **GET** requests run at the same time (`Promise.all`), all with the JWT.
- `GET /api/pets` returns a list of `PetResponse` (the owner's pets only).
- `GET /api/alerts?limit=10` returns the 10 newest scan alerts.
- `GET /api/dashboard/summary` returns `{petCount, scansThisMonth, newAlerts, notificationsActive}`.
- The answers go into state (`setPets`, `setAlerts`, `setSummary`), so React redraws the cards.
- Lines 39-43 (not shown) call `load` again every 10 seconds (`setInterval(load, 10000)`) so a new scan appears without refreshing.

### B4.2 Creating a pet with a photo upload to Cloudinary

Step 1, the photo. **File:** `frontend/src/components/PetForm.js` (lines 48-52)

```js
    try {
      const data = new FormData();
      data.append('file', file);
      const res = await api('/api/pets/photo', { method: 'POST', body: data });
      setForm((f) => ({ ...f, photoUrl: res.url }));
```

- Before this, lines 38-45 check in the browser that the file is an image and at most 5 MB.
- A `FormData` (a multipart "envelope" for files) gets one field named `file`.
- **POST** `/api/pets/photo` sends the file. The JWT is attached.
- The answer is `{ "url": "https://res.cloudinary.com/..." }`. Only the URL is saved in the form (`photoUrl`). The photo itself lives on Cloudinary, not in our database.

Step 2, the form. **File:** `frontend/src/components/PetForm.js` (lines 65-70)

```js
    try {
      const body = { ...form, ageYears: form.ageYears === '' ? null : Number(form.ageYears) };
      const saved = initial
        ? await api(`/api/pets/${initial.id}`, { method: 'PUT', body })
        : await api('/api/pets', { method: 'POST', body });
      onSaved(saved);
```

- `body` is all form fields: `name, species, breed, ageYears, photoUrl, ownerName, ownerPhone, careNotes, alertsEnabled`. Age is turned into a number.
- If there is no `initial` pet, it is a **create**: **POST** `/api/pets`.
- If there is one, it is an **edit**: **PUT** `/api/pets/{id}`.
- The answer is the saved pet (with its new `tagCode`, `publicUrl` and `qrUrl`). `onSaved` sends the user back to `/dashboard` (see `pets/new/page.js` line 17).

### B4.3 Editing a pet (PUT)

**File:** `frontend/src/app/(app)/pets/[id]/edit/page.js` (lines 16-20)

```js
  useEffect(() => {
    api(`/api/pets/${id}`)
      .then(setPet)
      .catch((e) => setError(e.message));
  }, [id]);
```

- The edit page first loads the pet with **GET** `/api/pets/{id}`. If the pet is someone else's, the backend says 404 "Pet not found" and the message is shown.
- Then it shows `<PetForm initial={pet} />`. On submit the same form sends **PUT** (see B4.2). PUT means "here is the whole new version of the pet": every field is sent and overwritten.

### B4.4 Deleting a pet

**File:** `frontend/src/app/(app)/dashboard/page.js` (lines 46-54)

```js
  async function handleDelete(pet) {
    if (!window.confirm(`Delete ${pet.name}'s Smart Pet ID? Its QR code will stop working.`)) return;
    try {
      await api(`/api/pets/${pet.id}`, { method: 'DELETE' });
      load();
    } catch (e) {
      setError(e.message);
    }
  }
```

- The browser asks "are you sure?".
- **DELETE** `/api/pets/{id}` with the JWT. The backend answers **204 No Content**, so `api()` returns `null`.
- `load()` reloads the list, so the card disappears.

### B4.5 Loading the QR image

**File:** `frontend/src/components/PetCard.js` (line 10, line 55, line 67)

```js
  const qrSrc = `${API_URL}/api/public/pets/${pet.tagCode}/qr`;
          <img src={qrSrc} alt={`QR code for ${pet.name}`} className="h-28 w-28 rounded-lg border border-slate-200 p-1" />
        <a href={`${qrSrc}?download=true&size=800`} className="btn-outline text-xs">
```

- The QR is not fetched with `api()`. It is a normal `<img>` whose `src` points to the backend: **GET** `/api/public/pets/{tagCode}/qr`.
- The URL is under `/api/public/`, so no token is needed (an `<img>` cannot send a token anyway).
- "Download QR" uses the same URL with `?download=true&size=800`, so the backend sends a bigger PNG as a file download.

### B4.6 The public pet page (no login)

**File:** `frontend/src/app/pet/[tagCode]/page.js` (lines 27-38)

```js
  useEffect(() => {
    let cancelled = false;
    async function run() {
      try {
        const info = await api(`/api/public/pets/${tagCode}`, { auth: false });
        if (cancelled) return;
        setPet(info);
        if (!preview && !scanned.current) {
          scanned.current = true; // guard against React strict-mode double effects
          const result = await api(`/api/public/pets/${tagCode}/scan`, { method: 'POST', auth: false });
          if (!cancelled) setScan(result);
        }
```

- `tagCode` comes from the URL, for example `/pet/PET-7K2MNG`.
- **GET** `/api/public/pets/{tag}` with `auth: false` reads the public info (name, species, breed, age, photo, owner name and phone, care notes). It does **not** record a scan.
- Then **POST** `/api/public/pets/{tag}/scan` records the scan and makes the backend send the ntfy alert. The answer is `ScanResult {scannedAt, alertsEnabled, ownerNotified, duplicate}`.
- `preview` is true when the owner opens "View public page" (`?preview=1`); then no scan is recorded.
- `scanned.current` stops React from sending the scan twice in development mode.
- The answer decides the green box text: "My owner has been alerted" (lines 90-100).

"Share my location" (lines 59-63):

```js
            await api(`/api/public/pets/${tagCode}/location`, {
              method: 'POST',
              auth: false,
              body: { latitude: pos.coords.latitude, longitude: pos.coords.longitude },
            });
```

- The browser asks the phone for GPS (`navigator.geolocation`). If allowed, **POST** `/api/public/pets/{tag}/location` sends `{latitude, longitude}`. The backend adds it to the newest scan and sends a second ntfy alert with a Google Maps link.

### B4.7 The owner's scan alerts panel

**File:** `frontend/src/components/ScanAlertsPanel.js` (lines 50-58)

```js
                  {a.status === 'NEW' && (
                    <button onClick={() => onStatus(a, 'SEEN')} className="btn-outline !px-2 !py-1 text-[11px]">
                      Mark seen
                    </button>
                  )}
                  {a.status !== 'RESOLVED' && (
                    <button onClick={() => onStatus(a, 'RESOLVED')} className="btn-outline !px-2 !py-1 text-[11px]">
                      Resolve
                    </button>
```

- Each alert shows the pet name, scan time, "Owner notified via ntfy" or "Notification not delivered" (from `a.notified`), and a map link if a location was shared.
- The buttons call `onStatus`, which is `handleStatus` in the dashboard:

**File:** `frontend/src/app/(app)/dashboard/page.js` (lines 56-63)

```js
  async function handleStatus(alert, status) {
    try {
      await api(`/api/alerts/${alert.id}/status`, { method: 'PATCH', body: { status } });
      load();
    } catch (e) {
      setError(e.message);
    }
  }
```

- **PATCH** `/api/alerts/{id}/status` with `{ "status": "SEEN" }` or `"RESOLVED"`. PATCH is used because only **one field** (status) changes.
- Then the list reloads.

## B5. Module 2 frontend actions

### B5.1 Creating a missing or found report

Client-side checks first. **File:** `frontend/src/components/lostfound/PetReportForm.js` (lines 21-30)

```js
function validate(form) {
  const errors = {};
  if (!form.species.trim()) errors.species = 'Species is required';
  if (!form.color.trim()) errors.color = 'Color is required';
  if (!form.description.trim()) errors.description = 'Description is required';
  if (!form.locationText.trim()) errors.locationText = 'Location is required';
  if (!form.eventDate) errors.eventDate = 'Date is required';
  else if (form.eventDate > todayIso()) errors.eventDate = 'The date cannot be in the future';
  if (!form.contactName.trim()) errors.contactName = 'Contact name is required';
  if (form.contactPhone.trim().length < 5) errors.contactPhone = 'Enter a valid phone number';
```

- This runs in the browser before anything is sent. It **mirrors** the backend rules, so most mistakes show at once. Lines 31-42 also check the phone characters, email format, latitude/longitude pairs and age 0-40.
- The backend checks everything again, because a browser can be bypassed.

Sending. **File:** `frontend/src/components/lostfound/PetReportForm.js` (lines 209-216)

```js
      const saved = initial
        ? await api(`/api/lost-found/reports/${initial.id}`, { method: 'PUT', body })
        : await api('/api/lost-found/reports', { method: 'POST', body });
      onSaved(saved);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
```

- `body` (built in lines 188-208) has: `type` (MISSING/FOUND), `petId` (optional, one of my pets), `petName, species, breed, color, sizeLabel, gender, approxAgeYears, description, distinguishingMarks, photoUrl, eventDate, locationText, latitude, longitude, contactName, contactPhone, contactEmail`.
- New report: **POST** `/api/lost-found/reports`. Edit: **PUT** `/api/lost-found/reports/{id}`.
- On error, `err.fieldErrors` (from the backend) is put into state, and each field shows its red message under the input.
- The photo goes first with **POST** `/api/lost-found/photo` (line 137), the same way as pet photos.
- "Pick one of my pets" loads **GET** `/api/pets` (line 87) and fills name, species, breed, age and photo.

### B5.2 Searching and filtering reports

**File:** `frontend/src/app/(app)/lost-found/page.js` (lines 55-64)

```js
        const params = {
          type: tab === 'ALL' ? '' : tab,
          q: query,
          species,
          status,
          page,
          size: PAGE_SIZE,
          ...(near ? { nearLat: near.lat, nearLng: near.lng, radiusKm: radius, sort } : {}),
        };
        const result = await api(`/api/lost-found/reports${toQuery(params)}`);
```

- The tab (All, Missing, Found), the search box text, species, status (Open/Resolved), page and page size (12) become **query parameters** (the part after `?` in a URL).
- "Near me" adds the user's GPS position, the radius (5, 10, 25 or 50 km) and the sort (nearest or newest).
- `toQuery` (in `lib/lostFoundFormat.js` lines 144-151) builds `?type=MISSING&q=brown&...` and skips empty values.
- **GET** `/api/lost-found/reports?...` returns `{items, page, size, totalElements, totalPages}`. The cards and the "Page 1 of 3" buttons are drawn from it.
- Typing is **debounced** (lines 35-38): the request waits 350 ms after the last key press. `requestId` (line 32) ignores old answers that arrive late.
- The "My reports" tab calls **GET** `/api/lost-found/reports/mine` instead (line 51).

### B5.3 Comparing two reports

On the board each card has a compare checkbox. `toggleCompare` (lines 97-99) keeps up to 3 ids. The floating button links to `/lost-found/compare?ids=4,9`.

**File:** `frontend/src/app/(app)/lost-found/compare/page.js` (lines 22-29)

```js
    const list = key ? key.split(',') : [];
    if (list.length < 2 || list.length > 3) {
      setError('Choose 2 or 3 reports to compare.');
      return;
    }
    api(`/api/lost-found/compare?ids=${key}`)
      .then(setData)
      .catch((e) => setError(e.message));
```

- The page reads the ids from its own URL, checks there are 2 or 3, then **GET** `/api/lost-found/compare?ids=4,9`.
- The answer has `reports` (the cards) and `fields` (rows like Color, Breed, Date, Location, each with a flag `MATCH`, `DIFFERENT` or `UNKNOWN`). `CompareTable` colours each row by its flag.

### B5.4 The weather advisory request

From the form. **File:** `frontend/src/components/lostfound/PetReportForm.js` (lines 163-169)

```js
    if (form.latitude === '' || form.longitude === '') {
      setWeatherError('Add the location coordinates first (use "Use my current location").');
      return;
    }
    setWeatherLoading(true);
    try {
      setWeather(await api(`/api/lost-found/weather${toQuery({ lat: form.latitude, lng: form.longitude })}`));
```

- The "Check search conditions" button needs coordinates. Then **GET** `/api/lost-found/weather?lat=..&lng=..`.
- The answer (`WeatherAdvice`) is shown by `WeatherAdviceCard`: level GOOD / CAUTION / POOR, reasons, tips, best 2-hour window.

From the detail page. **File:** `frontend/src/app/(app)/lost-found/[id]/page.js` (lines 62-65)

```js
    api(`/api/lost-found/reports/${id}/weather`)
      .then((w) => !cancelled && setWeather(w))
      .catch((e) => !cancelled && setWeatherError(e.status === 404 ? '' : 'Weather is not available right now.'))
      .finally(() => !cancelled && setWeatherLoading(false));
```

- **GET** `/api/lost-found/reports/{id}/weather`. This runs separately from loading the report (line 55) and the matches (line 69), so a slow weather service never blocks the page.

### B5.5 Resolving and deleting a report

- "Mark reunited": **PATCH** `/api/lost-found/reports/{id}/resolved` with `{ resolved: true, reason?, note? }` (detail page lines 82 and 92). For a missing report, `LostFoundResolveDialog` asks for the reason first.
- "Reopen": the same PATCH with `{ resolved: false }`.
- Delete: **DELETE** `/api/lost-found/reports/{id}` (line 105).

## B6. The QR + Lost & Found link on the frontend

### B6.1 The missing banner on the public page

**File:** `frontend/src/components/lostfound/LostFoundScanBanner.js` (lines 34-40)

```js
  useEffect(() => {
    if (!tagCode || loaded.current) return;
    loaded.current = true; // once, also under React strict mode
    api(`/api/public/lost-found/by-tag/${encodeURIComponent(tagCode)}`, { auth: false })
      .then(setStatus)
      .catch(() => setStatus(null)); // render nothing on any failure
  }, [tagCode]);
```

- The public pet page includes `<LostFoundScanBanner ... />` (page line 121).
- **GET** `/api/public/lost-found/by-tag/{tag}`, no token. Answer: `{missing, reportId, petName, petPhotoUrl, description, missingSince, lastSeenLocationText}`.
- If this request fails, the banner shows **nothing**, so the normal Module 1 scan flow is never broken.
- `missing: true` -> big red "{name} has been reported MISSING" banner with Call owner, Text owner, WhatsApp owner (only for numbers starting with `+`), "Send my location to the owner" and "I found this pet".
- `missing: false` -> only a small link "Found this pet? Let the owner know".

### B6.2 Sending a sighting

**File:** `frontend/src/components/lostfound/LostFoundScanBanner.js` (lines 49-53)

```js
      await api(`/api/public/lost-found/by-tag/${encodeURIComponent(tagCode)}/sighting`, {
        method: 'POST',
        auth: false,
        body,
      });
```

**File:** `frontend/src/components/lostfound/LostFoundSightingSheet.js` (lines 58-66)

```js
      await onSend({
        message,
        finderName: form.finderName.trim() || null,
        finderPhone: form.finderPhone.trim() || null,
        finderEmail: form.finderEmail.trim() || null,
        latitude: coords ? coords.lat : null,
        longitude: coords ? coords.lng : null,
        website: form.website,
      });
```

- **POST** `/api/public/lost-found/by-tag/{tag}/sighting`, no token. Body: message (required), optional name, phone, email, location, and `website`.
- `website` is a **honeypot**: a hidden field that people never see, so it stays empty. Bots fill every field, and the backend quietly ignores those.
- The one-tap button "Send my location to the owner" sends the same POST with the default message "I found your pet. My location is attached." (`lib/lostFoundLinks.js` line 4).
- On 429 (too many messages) the sheet shows the friendly limit message (lines 68-69). Other errors put `fieldErrors` under each input.

### B6.3 The MISSING badge on the owner's pet card

**File:** `frontend/src/components/lostfound/LostFoundPetStatus.js` (lines 13-23)

```js
function loadMissingIds() {
  if (!shared || Date.now() - shared.at > FRESH_MS) {
    shared = {
      at: Date.now(),
      promise: api('/api/lost-found/pets/missing-ids')
        .then((ids) => new Set((ids || []).map(Number)))
        .catch(() => null),
    };
  }
  return shared.promise;
}
```

- **GET** `/api/lost-found/pets/missing-ids` returns the ids of my pets that have an OPEN missing report.
- Only one request is made for all cards on the page (they share one promise for 15 seconds).
- Each card then shows `MissingBadge` (link to the report) or `ReportPetLink` ("Report missing").

### B6.4 The owner's Activity tab

**File:** `frontend/src/components/lostfound/LostFoundActivityTab.js` (lines 35-37)

```js
    api(`/api/lost-found/reports/${report.id}/activity`)
      .then((list) => !cancelled && setEvents(list))
      .catch((e) => !cancelled && setError(e.message));
```

**File:** `frontend/src/components/lostfound/LostFoundActivityTab.js` (line 48)

```js
      const res = await api(`/api/lost-found/follow-up/run?reportId=${report.id}`, { method: 'POST' });
```

- **GET** `/api/lost-found/reports/{id}/activity` returns a timeline: SCAN (QR scans), SIGHTING (finder messages with contact), REPORT_CREATED and FOUND.
- The ntfy alert's click link ends with `#activity`, and the detail page opens this tab automatically when it sees that (detail page lines 46-48).
- "Send me a follow-up reminder now" calls **POST** `/api/lost-found/follow-up/run?reportId={id}`.

## B7. Form validation and error display (summary)

| Layer | Where | Example |
| --- | --- | --- |
| HTML attributes | `required`, `min`, `max`, `maxLength`, `accept` on inputs | `PetForm.js` line 116-125 (age 0-40) |
| JavaScript checks before sending | `PetForm.uploadFile` (type, 5 MB), `PetReportForm.validate`, `LostFoundSightingSheet.submit` (message required) | see B5.1 |
| Backend bean validation | `@NotBlank`, `@Size`, `@Min`, `@Max`, `@Email`, `@Pattern` on DTOs + `@Valid` in controllers | see C2.2 |
| Backend service rules | date not in the future, both coordinates or none, my own pet only | see C3.1 |

Every backend error has the same shape `{message, fieldErrors}`. The frontend shows `message` in a red box and `fieldErrors[field]` under the matching input:

**File:** `frontend/src/components/PetForm.js` (lines 78-79)

```js
  const fieldError = (key) =>
    fieldErrors[key] ? <p className="mt-1 text-[11px] text-red-600">{fieldErrors[key]}</p> : null;
```

- If the backend said `fieldErrors.name = "Pet name is required"`, then `{fieldError('name')}` under the name input prints that text in red.

---

# PART C: THE BACKEND

## C1. The security layer

### C1.1 Which URLs are public

**File:** `backend/src/main/java/com/pettis/config/SecurityConfig.java` (lines 32-45)

```java
        http.csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/auth/register", "/api/auth/login").permitAll()
                        .requestMatchers("/api/public/**", "/uploads/**", "/error").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> {
                    res.setStatus(401);
                    res.setContentType("application/json");
                    res.getWriter().write("{\"message\":\"Authentication required\"}");
                }))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
```

- Line 32: CSRF protection is off. CSRF attacks use cookies; this app uses a token in a header, not cookies.
- Line 33: CORS is on. CORS lets the frontend (a different address) call the backend. Allowed origins are `FRONTEND_URL` and localhost:3000 (lines 55-63).
- Line 34: **STATELESS** means the server keeps no login session. Every request must bring its JWT.
- Line 36: `OPTIONS` requests (the browser's CORS "pre-check") are always allowed.
- Line 37: register and login are public (you have no token yet).
- Line 38: **everything under `/api/public/**` is public**. This is why the QR page, the QR image, the scan, the location share, the missing banner and the sighting form work **without login**. `/uploads/**` (local photos) is public too.
- Line 39: **every other URL needs a valid JWT** (all of `/api/pets`, `/api/alerts`, `/api/lost-found/**`).
- Lines 40-44: without a valid token the answer is 401 `{"message":"Authentication required"}`.
- Line 45: our `JwtAuthFilter` runs before Spring's own login filter.

### C1.2 Reading the JWT on every request

**File:** `backend/src/main/java/com/pettis/security/JwtAuthFilter.java` (lines 28-38)

```java
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(7);
            jwtService.validateAndGetEmail(token)
                    .flatMap(users::findByEmail)
                    .ifPresent(user -> {
                        var auth = new UsernamePasswordAuthenticationToken(
                                user, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    });
```

- Line 28: read the `Authorization` header.
- Line 31: cut off `"Bearer "` (7 characters) to get the token.
- Line 32: check the signature and expiry, and get the email inside.
- Line 33: load the `User` row by email (`SELECT ... FROM users WHERE email = ?`).
- Lines 35-37: store that user as "the logged-in user" for this request only.
- Later, a controller parameter `@AuthenticationPrincipal User user` receives exactly this `User` object. That is how the backend knows **who** is asking.

**File:** `backend/src/main/java/com/pettis/security/JwtService.java` (lines 28-35)

```java
    public String generate(String email) {
        Date now = new Date();
        return Jwts.builder()
                .subject(email)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(key)
                .compact();
```

- At login/register the token is built with the email as "subject", a start time and an end time (`JWT_EXPIRATION_MINUTES`).
- `signWith(key)` signs it with an HMAC-SHA key made from `JWT_SECRET` (must be 32+ characters, line 21-22). Nobody can change the token without the secret, because the signature would no longer match.

## C2. Module 1 backend, following one request: "Create a pet"

Request: `POST /api/pets` with JSON body and `Authorization: Bearer ...`.

### C2.1 Controller

**File:** `backend/src/main/java/com/pettis/controller/PetController.java` (lines 36-40)

```java
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PetResponse create(@AuthenticationPrincipal User user, @Valid @RequestBody PetRequest req) {
        return pets.create(user, req);
    }
```

- `@RestController` + `@RequestMapping("/api/pets")` (lines 14-15) make this class answer `/api/pets`.
- `@PostMapping`: this method answers **POST** `/api/pets`.
- `@ResponseStatus(HttpStatus.CREATED)`: success is **201 Created**.
- `@AuthenticationPrincipal User user`: the logged-in user from the JWT filter.
- `@RequestBody PetRequest req`: the JSON body becomes a `PetRequest` DTO.
- `@Valid`: check the rules written on `PetRequest` **before** the method runs. If one fails, the method never runs and the answer is 400.

The other pet endpoints in the same file:

| Line | Annotation | Request | Service call |
| --- | --- | --- | --- |
| 26 | `@GetMapping` | GET `/api/pets` | `pets.list(user)` |
| 31 | `@GetMapping("/{id}")` | GET `/api/pets/{id}` | `pets.get(user, id)` |
| 42 | `@PutMapping("/{id}")` | PUT `/api/pets/{id}` | `pets.update(user, id, req)` |
| 48 | `@DeleteMapping("/{id}")` + 204 | DELETE `/api/pets/{id}` | `pets.delete(user, id)` |
| 55 | `@PostMapping(value = "/photo", consumes = "multipart/form-data")` | POST `/api/pets/photo` | `photos.store(file)` |

### C2.2 Request DTO and validation

**File:** `backend/src/main/java/com/pettis/dto/PetDtos.java` (lines 13-24)

```java
    public record PetRequest(
            @NotBlank(message = "Pet name is required") @Size(max = 60) String name,
            @NotBlank(message = "Species is required") @Size(max = 40) String species,
            @Size(max = 60) String breed,
            @NotNull(message = "Age is required") @Min(value = 0, message = "Age cannot be negative")
                    @Max(value = 40, message = "Age looks too high") Integer ageYears,
            @Size(max = 600) String photoUrl,
            @NotBlank(message = "Owner name is required") @Size(max = 100) String ownerName,
            @NotBlank(message = "Owner phone is required") @Size(min = 5, max = 30, message = "Enter a valid phone number")
                    String ownerPhone,
            @Size(max = 1000) String careNotes,
            Boolean alertsEnabled) {}
```

- A Java `record` is a small class that just holds values.
- `@NotBlank`: must have text. `@Size(max = 60)`: at most 60 characters. `@NotNull`: must be sent. `@Min/@Max`: number range.
- The `message` is the exact text the user sees.
- Notice what is **not** here: no `id`, no `tagCode`, no `owner`. The client cannot choose those; the server sets them. That is one reason to use DTOs.

When a rule fails, this handler builds the error:

**File:** `backend/src/main/java/com/pettis/exception/GlobalExceptionHandler.java` (lines 29-35)

```java
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));
        String first = errors.values().stream().findFirst().orElse("Validation failed");
        return ResponseEntity.badRequest().body(new ApiError(first, errors));
    }
```

- `@RestControllerAdvice` (line 16) means "this class catches errors from all controllers".
- Each failed field goes into a map `field -> message`.
- The answer is **400** with `{ "message": "<first error>", "fieldErrors": { ... } }`. This is the format the frontend expects (B7).
- Other handlers in the same file: `ApiException` -> its own status (404, 400...), too-large upload -> 413 "Photo is too large (max 5 MB)", anything unexpected -> 500 "Something went wrong on the server".

### C2.3 Service

**File:** `backend/src/main/java/com/pettis/service/PetService.java` (lines 43-50)

```java
    @Transactional
    public PetResponse create(User owner, PetRequest req) {
        Pet pet = new Pet();
        pet.setOwner(owner);
        pet.setTagCode(generateUniqueTagCode());
        apply(pet, req);
        return toResponse(pets.save(pet));
    }
```

- `@Service` (line 16): Spring creates one object of this class and gives it to the controller.
- `@Transactional`: all database work in this method is one **transaction** (all or nothing).
- Line 46: the owner is always the logged-in user, never something from the JSON.
- Line 47: a new unique tag code is made.
- Line 48: `apply` copies the DTO fields into the entity (trimming text, turning blanks into `null`, `alertsEnabled` defaults to true).
- Line 49: `pets.save(pet)` -> **INSERT**. Then `toResponse` builds the response DTO.

How the tag code is made. **File:** `PetService.java` (lines 94-104)

```java
    private String generateUniqueTagCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder("PET-");
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            }
            code = sb.toString();
        } while (pets.existsByTagCode(code));
        return code;
    }
```

- Starts with `PET-` and adds 6 random characters from `CODE_CHARS` (line 20: letters and digits **without 0, O, 1 and I**, so it is easy to read off a collar).
- `SecureRandom` (line 21) is a random generator that is hard to guess.
- Line 102: if the code already exists in the database, try again. Example result: `PET-7K2MNG`.

**Rule: "another user's pet returns 404".** **File:** `PetService.java` (lines 64-66)

```java
    public Pet find(User owner, Long id) {
        return pets.findByIdAndOwner(id, owner).orElseThrow(() -> ApiException.notFound("Pet not found"));
    }
```

- `get`, `update` and `delete` all use `find`. It searches by id **and** owner. If the pet belongs to someone else, nothing is found, so the answer is **404 "Pet not found"**.
- Why 404 and not 403? A 403 ("forbidden") would tell an attacker "this id exists". 404 tells them nothing.

The response DTO links. **File:** `PetService.java` (lines 85-86 and 90-92)

```java
                p.getTagCode(), publicUrl(p.getTagCode()),
                props.backendUrl() + "/api/public/pets/" + p.getTagCode() + "/qr",
    public String publicUrl(String tagCode) {
        return props.frontendUrl() + "/pet/" + tagCode;
    }
```

- `publicUrl` = `FRONTEND_URL` + `/pet/` + tag, for example `https://<frontend>/pet/PET-7K2MNG`. **This is the text inside the QR code.**
- `qrUrl` = `BACKEND_URL` + `/api/public/pets/{tag}/qr` (the image address).
- `toResponse` also adds `scanCount` (`alerts.countByPet`) and `lastScanAt` (`alerts.findFirstByPetOrderByScannedAtDesc`), lines 81-82.

### C2.4 Repository

**File:** `backend/src/main/java/com/pettis/repository/PetRepository.java` (lines 11-20)

```java
public interface PetRepository extends JpaRepository<Pet, Long> {

    List<Pet> findByOwnerOrderByCreatedAtDesc(User owner);

    Optional<Pet> findByIdAndOwner(Long id, User owner);

    @Query("select p from Pet p join fetch p.owner where p.tagCode = :tagCode")
    Optional<Pet> findByTagCodeWithOwner(@Param("tagCode") String tagCode);

    boolean existsByTagCode(String tagCode);
```

- `extends JpaRepository<Pet, Long>`: we get `save`, `findById`, `delete`, `findAll` for free. `Long` is the type of the id.
- We never write the class. Spring reads the **method name** and writes the SQL:

| Method | SQL it effectively runs |
| --- | --- |
| `findByOwnerOrderByCreatedAtDesc(owner)` | `SELECT * FROM pets WHERE owner_id = ? ORDER BY created_at DESC` |
| `findByIdAndOwner(id, owner)` | `SELECT * FROM pets WHERE id = ? AND owner_id = ?` |
| `findByTagCodeWithOwner(tag)` (`@Query`, JPQL) | `SELECT p.*, u.* FROM pets p JOIN users u ON u.id = p.owner_id WHERE p.tag_code = ?` |
| `existsByTagCode(tag)` | `SELECT 1 FROM pets WHERE tag_code = ? LIMIT 1` |
| `save(pet)` (new) | `INSERT INTO pets (...) VALUES (...)` |
| `save(pet)` (existing) | `UPDATE pets SET ... WHERE id = ?` |
| `delete(pet)` | `DELETE FROM scan_alerts WHERE ...` then `DELETE FROM pets WHERE id = ?` (see D4) |

- **JPQL** (in `@Query`) is like SQL but uses class and field names (`Pet`, `p.tagCode`) instead of table and column names. `join fetch p.owner` loads the owner in the same query, because the scan flow needs the owner's ntfy topic.

### C2.5 Entity

**File:** `backend/src/main/java/com/pettis/model/Pet.java` (lines 18-24)

```java
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;
```

**File:** `backend/src/main/java/com/pettis/model/Pet.java` (lines 54-61)

```java
    @Column(nullable = false, unique = true, length = 20)
    private String tagCode;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "pet", cascade = CascadeType.REMOVE, orphanRemoval = true)
    private List<ScanAlert> scanAlerts = new ArrayList<>();
```

- `@Entity` + `@Table(name = "pets")` (lines 11-12): this class is the table `pets`.
- `@Id` + `@GeneratedValue(IDENTITY)`: the **primary key** `id`; the database gives the next number.
- `@ManyToOne` + `@JoinColumn(name = "owner_id")`: many pets belong to one user. This creates the **foreign key** column `owner_id` -> `users.id`. `LAZY` means the user is loaded only when needed.
- `@Column(nullable = false, unique = true, length = 20)` on `tagCode`: column `tag_code`, `NOT NULL`, `UNIQUE`, `varchar(20)`.
- `updatable = false` on `createdAt`: never changed by an UPDATE. It is filled by `@PrePersist onCreate()` (lines 63-66) just before the INSERT.
- `@OneToMany(... cascade = CascadeType.REMOVE, orphanRemoval = true)`: when a pet is deleted through JPA, its scan alerts are deleted first.
- `@Getter @Setter @NoArgsConstructor` (Lombok, lines 13-15) write the getters, setters and empty constructor for us.

### C2.6 Response DTO

**File:** `backend/src/main/java/com/pettis/dto/PetDtos.java` (lines 26-36)

```java
    public record PetResponse(
            Long id, String name, String species, String breed, Integer ageYears, String photoUrl,
            String ownerName, String ownerPhone, String careNotes, boolean alertsEnabled,
            String tagCode, String publicUrl, String qrUrl, long scanCount, Instant lastScanAt,
            Instant createdAt) {}

    /** What a finder sees after scanning. Contains no account data (no email, no ntfy topic). */
    public record PublicPetResponse(
            String name, String species, String breed, Integer ageYears, String photoUrl,
            String tagCode, String ownerName, String ownerPhone, String careNotes,
            boolean alertsEnabled) {}
```

- `PetResponse` is for the owner: includes the id, links and scan counts.
- `PublicPetResponse` is for strangers: **no** pet id, **no** account email, **no** ntfy topic. Only what the owner chose to show (owner name and phone are typed by the owner in the pet form, labelled "shown on public page").

## C3. The scan flow (Module 1)

### C3.1 The public controller

**File:** `backend/src/main/java/com/pettis/controller/PublicPetController.java` (lines 33-43)

```java
    @GetMapping("/{tagCode}")
    public PublicPetResponse info(@PathVariable String tagCode) {
        return scans.publicInfo(tagCode);
    }

    /** Called by the public page when it opens: records the scan and alerts the owner. */
    @PostMapping("/{tagCode}/scan")
    public ScanResult scan(@PathVariable String tagCode,
                           @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        return scans.recordScan(tagCode, userAgent);
    }
```

- Base path `/api/public/pets` (line 19). No `@AuthenticationPrincipal`, because there is no user.
- `@PathVariable String tagCode`: the `{tagCode}` part of the URL.
- GET only **reads** (so link previews in chat apps do not trigger alerts). POST **records** the scan.
- `User-Agent` is the browser/phone description; it is stored (max 300 characters) for the owner's information.

### C3.2 Recording the scan

**File:** `backend/src/main/java/com/pettis/service/ScanService.java` (lines 54-63)

```java
    public ScanResult recordScan(String tagCode, String userAgent) {
        Pet pet = findByTag(tagCode);
        Instant now = Instant.now();

        Optional<ScanAlert> last = alerts.findFirstByPetOrderByScannedAtDesc(pet);
        if (last.isPresent()
                && Duration.between(last.get().getScannedAt(), now).getSeconds() < props.scan().debounceSeconds()) {
            ScanAlert a = last.get();
            return new ScanResult(a.getScannedAt(), pet.isAlertsEnabled(), a.isNotified(), true);
        }
```

- Line 55: find the pet by tag (upper-cased); unknown tag -> 404 "This pet tag was not found" (lines 139-142).
- Lines 58-62: **debounce.** If the last scan of this pet was less than `SCAN_DEBOUNCE_SECONDS` ago, do not save a new row and do not send a new alert; just return the old one with `duplicate = true`. This stops refreshes from spamming the owner.

**File:** `ScanService.java` (lines 65-69)

```java
        ScanAlert alert = new ScanAlert();
        alert.setPet(pet);
        alert.setScannedAt(now);
        alert.setStatus(AlertStatus.NEW);
        alert.setUserAgent(userAgent == null ? null : userAgent.substring(0, Math.min(userAgent.length(), 300)));
```

**File:** `ScanService.java` (lines 71-80)

```java
        boolean notified = false;
        if (pet.isAlertsEnabled()) {
            String message = pet.getName() + "'s Smart Pet ID (" + pet.getTagCode() + ") was just scanned on "
                    + format(now) + ". Tap to open your dashboard.";
            notified = notifications.send(pet.getOwner().getNtfyTopic(), "Pettis scan alert", message,
                    props.frontendUrl() + "/dashboard", "dog,bell");
        }
        alert.setNotified(notified);
        alerts.save(alert);
        return new ScanResult(now, pet.isAlertsEnabled(), notified, false);
```

- Lines 65-69: build a new `ScanAlert` with status `NEW`.
- Lines 72-77: only if the owner switched alerts on, send an ntfy push to **the owner's own topic** with the time (in `APP_TIMEZONE`) and a link to the dashboard.
- Line 78: remember if ntfy accepted it (`notified` true/false).
- Line 79: `alerts.save(alert)` -> **INSERT INTO scan_alerts**. The scan is saved **even if ntfy failed**.
- Line 80: the answer tells the public page what to show.

### C3.3 Owner-side alert endpoints

**File:** `backend/src/main/java/com/pettis/controller/AlertController.java` (lines 27-31)

```java
    @PatchMapping("/alerts/{id}/status")
    public AlertResponse updateStatus(@AuthenticationPrincipal User user, @PathVariable Long id,
                                      @Valid @RequestBody StatusRequest req) {
        return scans.updateStatus(user, id, req.status());
    }
```

- **PATCH** `/api/alerts/{id}/status`, body `{ "status": "SEEN" }` (`StatusRequest`, `@NotNull`). `AlertStatus` is `NEW, SEEN, RESOLVED`.
- `ScanService.updateStatus` (lines 110-115) loads the alert with `findByIdAndPetOwner(alertId, owner)`, so another owner's alert is 404.

**File:** `backend/src/main/java/com/pettis/repository/ScanAlertRepository.java` (lines 17-21)

```java
    @Query("select a from ScanAlert a join fetch a.pet p where p.owner = :owner order by a.scannedAt desc")
    List<ScanAlert> findRecentByOwner(@Param("owner") User owner, Pageable pageable);

    @Query("select a from ScanAlert a join fetch a.pet p where a.id = :id and p.owner = :owner")
    Optional<ScanAlert> findByIdAndPetOwner(@Param("id") Long id, @Param("owner") User owner);
```

- `findRecentByOwner` = `SELECT ... FROM scan_alerts a JOIN pets p ON p.id = a.pet_id WHERE p.owner_id = ? ORDER BY a.scanned_at DESC LIMIT ?`. The `Pageable` adds the limit (the service caps it between 1 and 50).
- Alerts have no owner column; ownership is checked **through the pet**.

**File:** `backend/src/main/java/com/pettis/model/ScanAlert.java` (lines 20-33)

```java
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    private Pet pet;

    @Column(nullable = false)
    private Instant scannedAt;

    /** Filled in only if the finder taps "Share my location" on the public page. */
    private Double latitude;
    private Double longitude;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private AlertStatus status = AlertStatus.NEW;
```

- `pet_id` is a foreign key to `pets.id`.
- `@Enumerated(EnumType.STRING)`: the status is stored as the text `NEW`/`SEEN`/`RESOLVED`, not a number, so the database stays readable.

## C4. External API connections (Module 1)

### C4.1 Cloudinary (photo storage, signed upload)

**File:** `backend/src/main/java/com/pettis/service/PhotoStorageService.java` (lines 60-69)

```java
        if (props.cloudinary().isConfigured()) {
            try {
                return uploadToCloudinary(bytes, file.getOriginalFilename());
            } catch (Exception e) {
                log.warn("Cloudinary upload failed, falling back to local storage: {}", e.getMessage());
            }
        } else {
            log.info("Cloudinary keys not set - storing photo locally");
        }
        return storeLocally(bytes, EXTENSIONS.get(type.toLowerCase()));
```

- Lines 46-52 (before this) refuse empty files and anything that is not JPG, PNG, WEBP or GIF. Spring also refuses files over 5 MB (`spring.servlet.multipart.max-file-size=5MB`).
- If the three Cloudinary settings exist (`CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`), upload to Cloudinary.
- If not, or if Cloudinary fails, save the file in the local folder `UPLOAD_DIR` and serve it from `/uploads/...` (`WebConfig.java`). So the demo never breaks.

The signature. **File:** `PhotoStorageService.java` (lines 74-81)

```java
        AppProperties.Cloudinary c = props.cloudinary();
        long timestamp = Instant.now().getEpochSecond();
        String folder = c.folder();

        // Cloudinary signature: SHA-1 of alphabetically sorted params + api secret
        String toSign = "folder=" + folder + "&timestamp=" + timestamp + c.apiSecret();
        String signature = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(toSign.getBytes(StandardCharsets.UTF_8)));
```

- **What a signature is:** a "fingerprint" made from the upload settings **plus the secret**. Here: SHA-1 of `folder=<CLOUDINARY_FOLDER>&timestamp=<now>` followed by `CLOUDINARY_API_SECRET`.
- The **secret itself is never sent**. Cloudinary has the same secret, recomputes the fingerprint and compares. If they match, the upload is accepted.
- The timestamp makes each signature valid only for a short time, so an old one cannot be reused later.
- **Why signed?** An unsigned upload would let anyone who finds our cloud name upload files into our account. With signing, only our backend (which knows the secret) can upload. The secret stays on the server and never reaches the browser.

**File:** `PhotoStorageService.java` (lines 91-94)

```java
        body.add("api_key", c.apiKey());
        body.add("timestamp", String.valueOf(timestamp));
        body.add("folder", folder);
        body.add("signature", signature);
```

**File:** `PhotoStorageService.java` (lines 96-107)

```java
        Map<String, Object> response = http.post()
                .uri("https://api.cloudinary.com/v1_1/{cloud}/image/upload", c.cloudName())
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (response == null || response.get("secure_url") == null) {
            throw new IllegalStateException("Cloudinary returned no URL");
        }
        String url = (String) response.get("secure_url");
        return url.replace("/upload/", "/upload/" + OPTIMISE + "/");
```

- The backend sends **POST** `https://api.cloudinary.com/v1_1/{cloud name}/image/upload` as multipart with the file, `api_key`, `timestamp`, `folder` and `signature`.
- Cloudinary answers with JSON; `secure_url` is the https address of the photo.
- Line 107: **optimisation.** `OPTIMISE` (line 36) is `c_fill,g_auto,w_600,h_600,q_auto,f_auto`: crop to 600x600, keep the important part (`g_auto`), automatic quality and automatic format (for example WebP). Cloudinary does this when the image is first requested, just because the URL contains these words.

### C4.2 The QR code

**File:** `backend/src/main/java/com/pettis/service/QrCodeService.java` (lines 22-29)

```java
    public byte[] generatePng(String content, int size) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, Map.of(
                    EncodeHintType.MARGIN, 1,
                    EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out, new MatrixToImageConfig(DARK_GREEN, WHITE));
            return out.toByteArray();
```

- Uses **ZXing**, a free Java QR library (`com.google.zxing` `core` and `javase` in `pom.xml`).
- `encode(content, ...)` turns the text into a grid of black and white squares (`BitMatrix`).
- Error correction `M` means about 15% of the code can be dirty or scratched and it still scans.
- The grid is drawn as a PNG in dark green on white and returned as bytes.

**File:** `backend/src/main/java/com/pettis/controller/PublicPetController.java` (lines 54-64)

```java
        String code = tagCode.trim().toUpperCase();
        scans.publicInfo(code); // 404 if the tag does not exist
        int px = Math.max(120, Math.min(size, 1024));
        ResponseEntity.BodyBuilder res = ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .contentType(MediaType.IMAGE_PNG);
        if (download) {
            res.header(HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment().filename("pettis-" + code + "-qr.png").build().toString());
        }
        return res.body(qr.generatePng(pets.publicUrl(code), px));
```

- **What URL is inside the QR:** `pets.publicUrl(code)` = `FRONTEND_URL/pet/{tagCode}` (C2.3).
- The size is kept between 120 and 1024 pixels (default 360).
- The browser may cache the image for 1 hour.
- With `download=true` the PNG is sent as a file named `pettis-PET-XXXXXX-qr.png`.
- The QR is **made fresh on each request**. It is **not stored** in the database or on Cloudinary; only the tag code is stored.
- Important for demos: if `FRONTEND_URL` is `localhost`, a phone cannot open it. `backend/.env.example` says to use the laptop's LAN IP (or the tunnel from `start-tunnel.ps1`).

### C4.3 ntfy push notifications

**File:** `backend/src/main/java/com/pettis/service/NotificationService.java` (lines 39-43)

```java
    public boolean send(String topic, String title, String message, String clickUrl, String tags) {
        if (!props.ntfy().enabled()) {
            log.info("ntfy disabled - would have sent to {}: {}", topic, message);
            return false;
        }
```

**File:** `backend/src/main/java/com/pettis/service/NotificationService.java` (lines 44-58)

```java
        try {
            RestClient.RequestBodySpec req = http.post()
                    .uri(URI.create(props.ntfy().baseUrl() + "/" + topic))
                    .header("Title", title)
                    .header("Priority", "high")
                    .header("Tags", tags);
            if (clickUrl != null && !clickUrl.isBlank()) {
                req.header("Click", clickUrl);
            }
            req.body(message).retrieve().toBodilessEntity();
            return true;
        } catch (Exception e) {
            log.warn("ntfy notification failed for topic {}: {}", topic, e.getMessage());
            return false;
        }
```

- **ntfy** (ntfy.sh) is a free push service. You "subscribe" to a **topic** (a name) in the ntfy app or browser. Anyone who POSTs to that topic makes your phone ring. No account and no API key.
- Line 40: if `NTFY_ENABLED` is false, nothing is sent.
- Line 46: the URL is `NTFY_BASE_URL` + `/` + **the owner's topic**. Each user gets a private random topic at registration (`AuthService.generateUniqueTopic`: `pettis-` + 14 random characters), shown on the dashboard's `NotificationCard`.
- Headers: `Title`, `Priority: high`, `Tags` (emoji like `dog,bell`), and `Click` (the page that opens when the notification is tapped).
- The message text is the body.
- **If ntfy is down:** timeouts are 3 s to connect and 5 s to read (lines 26-28). Any error is caught, logged, and `false` is returned. The scan is still saved with `notified = false`, the owner still sees it on the dashboard ("Notification not delivered"), and the finder still sees the page. **A failure never breaks the request.**

---

## C5. Module 2 backend, following one request: "Create a report"

Request: `POST /api/lost-found/reports` with the report JSON and the JWT.

### C5.1 Controller

**File:** `backend/src/main/java/com/pettis/controller/PetReportController.java` (lines 70-74)

```java
    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public PetReportResponse create(@AuthenticationPrincipal User user, @Valid @RequestBody PetReportRequest req) {
        return reports.create(user, req);
    }
```

- Base path `/api/lost-found` (line 25). Not under `/api/public`, so **login is required** for every endpoint here.
- All endpoints of this controller:

| Line | Method + path | Service |
| --- | --- | --- |
| 42 | GET `/reports` (search) | `PetReportService.search` |
| 60 | GET `/reports/mine` | `PetReportService.mine` |
| 65 | GET `/reports/{id}` | `PetReportService.get` |
| 70 | POST `/reports` | `PetReportService.create` |
| 76 | PUT `/reports/{id}` | `PetReportService.update` |
| 82 | DELETE `/reports/{id}` | `PetReportService.delete` |
| 92 | PATCH `/reports/{id}/resolved` | `LostFoundScanLinkService.resolve` |
| 98 | GET `/reports/{id}/matches` | `PetReportService.findMatches` |
| 104 | GET `/compare?ids=1,2` | `PetReportService.compare` |
| 118 | GET `/reports/{id}/weather` | `LostFoundWeatherService.forReport` |
| 125 | GET `/weather?lat&lng` | `LostFoundWeatherService.forCoordinates` |
| 139 | POST `/photo` (multipart) | `PetReportPhotoService.upload` -> `PhotoStorageService.store` |

Query parameters are read as text and parsed by small helpers (lines 146-181), so a bad value like `page=abc` gives a clear 400 "page must be a whole number".

### C5.2 Request DTO

**File:** `backend/src/main/java/com/pettis/dto/PetReportDtos.java` (lines 26-34)

```java
    public record PetReportRequest(
            @NotNull(message = "Choose Missing or Found") PetReportType type,
            Long petId,
            @Size(max = 60, message = "Pet name must be at most 60 characters") String petName,
            @NotBlank(message = "Species is required")
                    @Size(max = 40, message = "Species must be at most 40 characters") String species,
            @Size(max = 60, message = "Breed must be at most 60 characters") String breed,
            @NotBlank(message = "Color is required")
                    @Size(max = 60, message = "Color must be at most 60 characters") String color,
```

- Continues to line 58: description (required, max 1000), photoUrl (must be `http(s)://...`), eventDate (required), locationText (required, max 200), latitude -90..90, longitude -180..180, contactName and contactPhone (required; phone only digits, spaces, `+ - ( )`), contactEmail (`@Email`).

### C5.3 Service rules

**File:** `backend/src/main/java/com/pettis/service/PetReportService.java` (lines 73-84)

```java
    @Transactional
    public PetReportResponse create(User user, PetReportRequest req) {
        if (reports.countByReporterAndStatus(user, PetReportStatus.OPEN) >= MAX_OPEN_REPORTS) {
            throw ApiException.badRequest("You already have " + MAX_OPEN_REPORTS
                    + " open reports. Mark one as reunited or delete one before adding another.");
        }
        PetReport r = new PetReport();
        r.setReporter(user);
        apply(r, user, req);
        ensureOnlyOpenMissing(r);
        return toResponse(reports.save(r), user);
    }
```

- Line 75: **limit** of 20 open reports per user (`MAX_OPEN_REPORTS`, line 37). This stops spam.
- Line 80: the reporter is the logged-in user.
- Line 81: `apply` runs `validate` (lines 228-242: date cannot be in the future, give both coordinates or neither, ranges) and checks `petId` is **one of my own pets** (lines 201-205, "Choose one of your own pets").
- Line 82: `ensureOnlyOpenMissing` (lines 143-154): **one pet can have only one OPEN missing report**, so the QR page always points to one report. A second one gives 400 on the `petId` field.
- Line 83: **INSERT INTO pet_reports**.

Field-specific service errors use `PetReportFieldException` and are turned into `{message, fieldErrors}` by `LostFoundExceptionHandler` (only for `PetReportController`).

**"Only the reporter can edit"**. **File:** `PetReportService.java` (lines 182-185)

```java
    public PetReport findOwn(User user, Long id) {
        return reports.findByIdAndReporter(id, user)
                .orElseThrow(() -> ApiException.notFound("Report not found"));
    }
```

- `update`, `delete` and `setResolved` use `findOwn`. Someone else's report -> 404. Anyone logged in may **read** a report (`findAny`), but only the reporter may change it.

### C5.4 Search (with filters, paging and "near me")

**File:** `PetReportService.java` (lines 271-279)

```java
        Specification<PetReport> spec = buildSpec(type, status, f.species(), f.q(), f.eventDateFrom(),
                near ? new double[] {f.nearLat(), f.nearLng(), radius} : null);
        Sort newest = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

        if (!near) {
            Page<PetReport> result = reports.findAll(spec, PageRequest.of(page, size, newest));
            List<PetReportSummary> items = result.getContent().stream().map(r -> toSummary(r, user, null)).toList();
            return new PetReportPage(items, page, size, result.getTotalElements(), result.getTotalPages());
        }
```

- A **Specification** is a way to build a `WHERE` clause piece by piece, only for the filters that were given.
- `PageRequest.of(page, size, newest)` adds `ORDER BY created_at DESC, id DESC LIMIT size OFFSET page*size`. Default size 12, max 50. Status defaults to `OPEN`.
- Spring also runs a `COUNT(*)` to know `totalElements` and `totalPages`.

The text search part. **File:** `PetReportService.java` (lines 316-323)

```java
            if (q != null && !q.isBlank()) {
                String like = "%" + escapeLike(q.trim().toLowerCase(Locale.ROOT)) + "%";
                p.add(cb.or(
                        cb.like(cb.lower(root.<String>get("petName")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("breed")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("color")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("description")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("locationText")), like, '\\')));
```

- The search word is searched in name, breed, color, description and location, ignoring upper/lower case. In SQL: `WHERE (lower(pet_name) LIKE '%brown%' OR lower(breed) LIKE ... )`.
- `escapeLike` makes `%` and `_` typed by the user be normal characters, not wildcards.

**Near me** (lines 281-299): the database first keeps only rows inside a square "box" around the user (`latitude BETWEEN ... AND ...`, lines 328-337; 1 degree of latitude is about 111 km). Then Java computes the exact distance with the **haversine formula** (`haversineKm`, lines 414-420: the distance between two points on a sphere with Earth radius 6371 km), drops reports outside the radius (1-200 km, default 10) and sorts by nearest if asked. Reports without coordinates are not shown in a near-me search.

### C5.5 The matching score (for "Possible matches")

**File:** `PetReportService.java` (lines 346-350)

```java
    public List<MatchResult> findMatches(User user, Long id) {
        PetReport report = findAny(id);
        PetReportType opposite = report.getType() == PetReportType.MISSING ? PetReportType.FOUND : PetReportType.MISSING;
        List<PetReport> candidates = reports.findMatchCandidates(opposite, PetReportStatus.OPEN, report.getSpecies(),
                report.getId(), PageRequest.of(0, MATCH_CANDIDATES));
```

- For a MISSING report, candidates are OPEN FOUND reports of the **same species** (and the other way round), newest 300 (`MATCH_CANDIDATES`).
- Repository query (`PetReportRepository.java` lines 39-43): `where r.type = :type and r.status = :status and lower(r.species) = lower(:species) and r.id <> :excludeId order by r.createdAt desc`.
- Each candidate gets a score; only scores of 30 or more are kept (`MATCH_THRESHOLD`), best first, at most 5 (`MAX_MATCHES`).

The weights. **File:** `PetReportService.java` (lines 48-54)

```java
    public static final int W_COLOR = 25;
    public static final int W_DATE = 20;
    public static final int W_BREED = 15;
    public static final int W_DISTANCE = 15;
    public static final int W_SIZE = 10;
    public static final int W_KEYWORDS = 10;
    public static final int W_GENDER = 5;
```

How `scoreMatch` (lines 469-570) works, in plain words:

1. **Different species = 0**, stop (lines 471-474).
2. **Color (25):** shared color words, with synonyms like gray/grey, ginger/orange (lines 478-489).
3. **Breed (15):** only if both reports name a real breed ("mixed", "local", "unknown" are ignored). Same = full, a shared word = half (lines 492-506).
4. **Size (10):** same size = full, next size (small/medium) = 40% (lines 509-518).
5. **Gender (5):** only if both are known (lines 521-529).
6. **Date (20):** found 0-7 days after last seen = full; then less and less until 60 days = 0; found *before* it went missing = 0 (lines 532-548).
7. **Distance (15):** only if both have coordinates. 5 km or less = full, 50 km or more = 0 (lines 551-558).
8. **Keywords (10):** shared words of 4+ letters in description and distinguishing marks; 3 shared words = full (lines 561-566).
9. **Rescale:** parts that could not be compared are left out, and the total is turned into 0-100: `score = round(100 * earned / possible)` (line 568).

Each part also adds a human reason ("Same color: brown", "2.3 km apart"), so the user sees **why** a report matched.

### C5.6 Compare

**File:** `PetReportService.java` (lines 367-372)

```java
        if (ids == null || ids.size() < 2 || ids.size() > 3) {
            throw ApiException.badRequest("Choose 2 or 3 reports to compare");
        }
        if (new HashSet<>(ids).size() != ids.size()) {
            throw ApiException.badRequest("Choose different reports to compare");
        }
```

- 2 or 3 different ids only. Then `reports.findAllById(ids)` (= `SELECT ... WHERE id IN (...)`) loads them, and `compareFields` (lines 573-592) builds one row per property: Report type, Species, Breed, Color, Size, Gender, Approx. age, Name, Date seen/found, Location, Distinguishing marks.
- Each row's flag: `MATCH` (all equal, ignoring case), `DIFFERENT`, or `UNKNOWN` (one report is missing that value). Colors match if they share a color word; dates match within 7 days; locations match within 5 km when coordinates exist.

### C5.7 Privacy: how private contact details are protected

**File:** `PetReportService.java` (lines 398-404)

```java
    public static PetReportSummary toSummary(PetReport r, User user, Double distanceKm) {
        boolean contact = notBlank(r.getContactPhone()) || notBlank(r.getContactEmail());
        return new PetReportSummary(r.getId(), r.getType(), r.getStatus(), r.getPetName(), r.getSpecies(),
                r.getBreed(), r.getColor(), r.getSizeLabel(), r.getGender(), r.getPhotoUrl(), r.getEventDate(),
                r.getLocationText(), preview(r.getDescription(), 140), distanceKm, maskPhone(r.getContactPhone()),
                contact, isMine(r, user), r.getCreatedAt(), r.getResolvedAt());
    }
```

- Lists (board, search, matches, compare) use `PetReportSummary`. It has **no full phone, no email and no exact coordinates**: only a masked phone (`maskPhone`, e.g. `+880 17** ***345`), a yes/no `contactAvailable` and a 140-character description preview.
- The full phone and email are only in `PetReportResponse`, sent by `GET /reports/{id}` to **logged-in** users who open the detail page.
- The public QR page never gets the report's contact (C6.1).
- The entity comment says the location should be "an area or street, never a private home address" (`PetReport.java` line 85).

### C5.8 Repository and Entity

**File:** `backend/src/main/java/com/pettis/repository/PetReportRepository.java` (lines 19-30)

```java
public interface PetReportRepository extends JpaRepository<PetReport, Long>, JpaSpecificationExecutor<PetReport> {

    /** Any report, with its reporter loaded for the detail page. */
    @Query("select r from PetReport r join fetch r.reporter where r.id = :id")
    Optional<PetReport> findByIdWithReporter(@Param("id") Long id);

    /** Only when the user is the reporter. Someone else's report is "not found" (404). */
    @Query("select r from PetReport r join fetch r.reporter where r.id = :id and r.reporter = :reporter")
    Optional<PetReport> findByIdAndReporter(@Param("id") Long id, @Param("reporter") User reporter);

    @Query("select r from PetReport r where r.reporter = :reporter order by r.createdAt desc, r.id desc")
    List<PetReport> findMine(@Param("reporter") User reporter);
```

- `JpaSpecificationExecutor` adds `findAll(spec, pageable)` used by search.
- `findByIdAndReporter` = `SELECT ... FROM pet_reports r JOIN users u ON ... WHERE r.id = ? AND r.reporter_id = ?`.

**File:** `backend/src/main/java/com/pettis/model/PetReport.java` (lines 33-44)

```java
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10)
    private PetReportType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private PetReportStatus status = PetReportStatus.OPEN;
```

**File:** `backend/src/main/java/com/pettis/model/PetReport.java` (lines 46-48)

```java
    /** One of the reporter's own pets, if they picked one. No foreign key on purpose. */
    @Column(name = "pet_id")
    private Long petId;
```

- `reporter_id` is a foreign key to `users.id` with **ON DELETE CASCADE** (`@OnDelete`): if a user row is deleted, the database deletes that user's reports too.
- `type` = `MISSING`/`FOUND`, `status` = `OPEN`/`RESOLVED` (stored as text).
- `pet_id` is a **plain number with no foreign key, on purpose**: deleting a pet never fails because a report points to it.
- `@PrePersist` sets `createdAt` and `updatedAt`; `@PreUpdate` refreshes `updatedAt` (lines 128-137).
- The table also has indexes (lines 18-23) on `reporter_id`, `(type, status)`, `species` and `created_at` to make searches fast.

### C5.9 Weather: Open-Meteo

**File:** `backend/src/main/java/com/pettis/service/LostFoundWeatherService.java` (lines 128-133)

```java
        String key = cacheKey(lat, lng);
        Instant now = clock.get();
        CacheEntry hit = cache.get(key);
        if (hit != null && now.isBefore(hit.expiresAt())) {
            return withPlace(hit.advice(), placeName);
        }
```

**File:** `backend/src/main/java/com/pettis/service/LostFoundWeatherService.java` (lines 134-143)

```java
        try {
            URI uri = UriComponentsBuilder.fromHttpUrl(props.getBaseUrl() + "/forecast")
                    .queryParam("latitude", round2(lat))
                    .queryParam("longitude", round2(lng))
                    .queryParam("current", "temperature_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m")
                    .queryParam("hourly", "temperature_2m,precipitation_probability,wind_speed_10m,weather_code")
                    .queryParam("forecast_days", 2)
                    .queryParam("timezone", "auto")
                    .encode()
                    .build().toUri();
```

- **The cache:** the key is the coordinates rounded to 2 decimals (about 1 km), e.g. `"23.81,90.41"`. A result is kept in memory for 15 minutes (`CACHE_TTL`, line 40), at most 500 entries. Nearby reports share one result, and Open-Meteo is not called again and again.
- **The URL:** `WEATHER_BASE_URL` (default `https://api.open-meteo.com/v1`, `LostFoundWeatherProperties.java` line 14) + `/forecast?latitude=..&longitude=..&current=...&hourly=...&forecast_days=2&timezone=auto`. **No API key.**
- `current` asks for temperature, "feels like" temperature, rain amount, weather code and wind now. `hourly` asks for the next 48 hours of temperature, rain chance, wind and weather code.
- If a report has no coordinates, `forReport` (lines 108-122) first asks the **geocoding** API (`WEATHER_GEOCODING_URL`, default `https://geocoding-api.open-meteo.com/v1/search?name=<first part of the location>&count=10`) to turn "Mirpur 10, Dhaka" into coordinates.

**What the advisory is based on.** **File:** `LostFoundWeatherService.java` (lines 349-360)

```java
        if (code != null && code >= 95 && code <= 99) {
            poor.add("Thunderstorm: stay indoors until it passes");
        }
        if ((code != null && (code == 65 || code == 67 || code == 82))
                || (precipitationMm != null && precipitationMm >= HEAVY_RAIN_MM)) {
            poor.add("Heavy rain");
        }
        if (windKmh != null && windKmh > POOR_WIND) {
            poor.add(String.format(Locale.ROOT, "Very strong wind (%.0f km/h)", windKmh));
        } else if (windKmh != null && windKmh > CAUTION_WIND) {
            caution.add(String.format(Locale.ROOT, "Windy (%.0f km/h)", windKmh));
        }
```

| Level | When (from `rate`, lines 345-378, thresholds lines 48-56) |
| --- | --- |
| **POOR** | thunderstorm (weather codes 95-99), heavy rain (codes 65, 67, 82 or at least 7.6 mm/h), wind over 40 km/h, feels like below 5 °C or above 38 °C |
| **CAUTION** | rain chance over 50%, wind over 25 km/h, feels like below 10 °C or above 33 °C |
| **GOOD** | none of the above |

- `assess` (lines 295-342) also finds the **best 2-hour window** in the next 24 hours: the pair of hours with the fewest problems, with extra cost for dark hours (before 06:00 or from 19:00).
- `tips` (lines 424-447) adds practical advice: hot pavement, pets hide from rain, cold night, wind carries sound away, and "bring a recent photo, treats, a leash and a torch".
- **Never fails loudly** (lines 151-155): any timeout (3 s connect, 6 s read), HTTP error or bad JSON returns `available = false` with a message like "Weather is unavailable right now. You can still search: stay safe and carry water." The page still works.
- The answer includes `attribution: "Weather data by Open-Meteo.com"`, which Open-Meteo asks for.

---

## C6. The QR + Lost & Found link (backend)

### C6.1 Public: is this pet missing?

**File:** `backend/src/main/java/com/pettis/controller/LostFoundPublicController.java` (lines 28-31)

```java
    @GetMapping("/by-tag/{tagCode}")
    public ResponseEntity<TagMissingStatus> status(@PathVariable String tagCode) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(link.missingStatusByTag(tagCode));
    }
```

- Path `/api/public/lost-found/by-tag/{tag}`: public (no login).
- `noStore()`: never cached, so the banner disappears as soon as the owner marks the pet found.

**File:** `backend/src/main/java/com/pettis/service/LostFoundScanLinkService.java` (lines 127-134)

```java
    public TagMissingStatus missingStatusByTag(String tagCode) {
        Pet pet = findPet(tagCode);
        return openMissingReport(pet)
                .map(r -> new TagMissingStatus(true, r.getId(), pet.getName(),
                        r.getPhotoUrl() != null ? r.getPhotoUrl() : pet.getPhotoUrl(), r.getDescription(),
                        r.getEventDate(), r.getLocationText()))
                .orElseGet(() -> new TagMissingStatus(false, null, pet.getName(), null, null, null, null));
    }
```

- Finds the pet by tag, then its newest OPEN MISSING report **filed by the pet's own owner** (`openMissingReport`, lines 345-351, query `findByPetIdAndTypeAndStatusOrderByCreatedAtDesc`).
- Missing: returns the photo, description, missing-since date and last-seen area.
- Not missing: only the pet name.
- **Never** returns the owner's email or the report's contact phone/email.

### C6.2 Public: the finder's sighting

**File:** `LostFoundScanLinkService.java` (lines 143-156)

```java
    public boolean submitSighting(String tagCode, SightingRequest req, String clientIp) {
        if (req != null && req.website() != null && !req.website().isBlank()) {
            log.info("Sighting ignored: honeypot field was filled");
            return false;
        }
        CleanSighting c = validate(req);
        String ipHash = hashIp(linkProps.getIpSalt(), clientIp);
        String tag = normalizeTag(tagCode);
        String limited = limiter.tryAcquire(ipHash, tag == null ? "" : tag);
        if (limited != null) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, limited);
        }
        Pet pet = findPet(tagCode);
        PetReport open = openMissingReport(pet).orElse(null);
```

The order of checks:

1. **Honeypot** (lines 144-147): hidden `website` field filled -> it is a bot; save nothing, answer 202 `{ok:true}` so the bot learns nothing.
2. **Validation** (line 148, `validate` lines 375-418): message required (max 500), name max 100, phone 5+ digits and only `0-9 + - ( ) .`, a valid email, both coordinates or none. Control characters are removed (`cleanText`, `cleanLine`). All errors are returned together as 400 `{message, fieldErrors}` (via `LostFoundPublicExceptionHandler`).
3. **Privacy-safe IP** (line 149): the finder's IP is turned into a SHA-256 hash with a secret salt (`LOSTFOUND_IP_SALT`). The raw IP is **never stored**.
4. **Rate limit** (lines 151-154): `LostFoundSightingRateLimiter` allows at most 5 messages per tag per device and 20 per device per hour (lines 20-22). Over the limit -> **429 Too Many Requests**.
5. **Tag lookup** (line 155): unknown tag -> 404.
6. Lines 158-172: build a `PetSighting` (with `reportId` set if the pet is missing) and **INSERT INTO pet_sightings**.
7. Line 174: `notifyOwner`.

**File:** `LostFoundScanLinkService.java` (lines 180-184)

```java
            String name = asciiTitle(pet.getName(), "your pet");
            String title = open != null ? "Someone found " + name + "!" : "Someone reports seeing " + name;
            String click = frontendUrl() + (open != null ? "/lost-found/" + open.getId() + "#activity" : "/dashboard");
            boolean sent = notifications.send(pet.getOwner().getNtfyTopic(), title, sightingBody(c, open != null),
                    click, open != null ? "rotating_light,dog" : "dog,speech_balloon");
```

- Uses the **same** `NotificationService.send` and the owner's topic.
- Title: "Someone found Luna!" if missing, otherwise "Someone reports seeing Luna". Titles go in an HTTP header, so non-ASCII names are cleaned (`asciiTitle`).
- Tapping opens the report's **Activity** tab.
- The body (`sightingBody`, lines 194-212) has the message, the area and a Google Maps link, but **not** the finder's phone or email; those stay inside the app.
- The ntfy call is inside `try/catch` (lines 179-190): a failure is only logged. The sighting is already saved.

### C6.3 The scan records are only read

**File:** `backend/src/main/java/com/pettis/repository/LostFoundScanReadRepository.java` (lines 14-23)

```java
public interface LostFoundScanReadRepository extends Repository<ScanAlert, Long> {

    /** Scans of one pet at or after a time, newest first (at most 200, for the activity timeline). */
    List<ScanAlert> findTop200ByPetIdAndScannedAtGreaterThanEqualOrderByScannedAtDesc(Long petId, Instant from);

    /** The newest scan of one pet (for the follow-up reminder's "latest activity"). */
    Optional<ScanAlert> findFirstByPetIdOrderByScannedAtDesc(Long petId);

    /** True when the pet's tag was scanned at or after a time (for the default resolved reason). */
    boolean existsByPetIdAndScannedAtGreaterThanEqual(Long petId, Instant from);
```

- It extends the bare `Repository`, not `JpaRepository`, so it **has no save or delete**. Module 2 can only **read** `scan_alerts`; the Module 1 scan flow (`ScanService`) is unchanged.
- First method = `SELECT ... FROM scan_alerts WHERE pet_id = ? AND scanned_at >= ? ORDER BY scanned_at DESC LIMIT 200`.

### C6.4 The owner's activity timeline and resolving

- `activity(reportId, user)` (lines 223-247): `findOwn` (404 for others), then loads the pet's scans and sightings since the report was created, merges them with REPORT_CREATED and FOUND into one list (newest first, `buildActivity` lines 250-283), and marks the sightings as **seen** (`seenByOwner = true`, saved with `saveAll`).
- `resolve` (lines 309-323): **PATCH** `/reports/{id}/resolved`. If the owner gives no reason for a missing report, the default is chosen by `defaultResolvedReason`:

**File:** `LostFoundScanLinkService.java` (lines 325-332)

```java
    LostFoundResolvedReason defaultResolvedReason(PetReport r) {
        if (r.getPetId() != null && r.getCreatedAt() != null
                && (scans.existsByPetIdAndScannedAtGreaterThanEqual(r.getPetId(), r.getCreatedAt())
                || sightings.existsByPetIdAndCreatedAtGreaterThanEqual(r.getPetId(), r.getCreatedAt()))) {
            return LostFoundResolvedReason.FOUND_VIA_QR_SCAN;
        }
        return LostFoundResolvedReason.FOUND_OTHER_WAY;
    }
```

- If the tag was scanned, or a finder wrote in, **after** the report was created -> `FOUND_VIA_QR_SCAN`. Otherwise `FOUND_OTHER_WAY`. (A third reason, `NO_LONGER_MISSING`, can be chosen by the owner.)
- A scan alone **never** resolves a report automatically; the owner decides.

### C6.5 The follow-up reminder

**File:** `backend/src/main/java/com/pettis/service/LostFoundFollowUpScheduler.java` (lines 75-76)

```java
    @Scheduled(cron = "${lostfound.followup.cron:0 0 9 * * *}", zone = "${app.timezone:Asia/Dhaka}")
    public void sendDueFollowUps() {
```

**File:** `backend/src/main/java/com/pettis/service/LostFoundFollowUpScheduler.java` (lines 152-162)

```java
    public static boolean isDue(Instant createdAt, Instant latestActivity, Instant lastFollowUpAt, Instant now,
                                int days) {
        Instant cutoff = now.minus(Duration.ofDays(days));
        if (createdAt == null || createdAt.isAfter(cutoff)) {
            return false;
        }
        if (latestActivity != null && latestActivity.isAfter(cutoff)) {
            return false;
        }
        return lastFollowUpAt == null || !lastFollowUpAt.isAfter(cutoff);
    }
```

- `@Scheduled(cron = ...)`: Spring runs this method by itself every day at 09:00 in the app time zone (setting `LOSTFOUND_FOLLOWUP_CRON`). `@EnableScheduling` is in `SchedulingConfig.java`.
- `isDue`: a reminder is sent only when the report, its latest activity (scan or sighting) and the last reminder are all older than `LOSTFOUND_FOLLOWUP_DAYS` (default 3).
- The ntfy text (`reminderBody`, lines 191-211) says how many quiet days, gives tips (share the report, call shelters, posters, search at dawn and dusk) and the current weather level (GOOD/CAUTION/POOR) from `LostFoundWeatherService`.
- After sending, `markFollowedUp` runs one small `UPDATE pet_reports SET last_follow_up_at = ? WHERE id = ?` (it does not touch `updated_at` or the owner's edits).
- The manual button has a 1-minute cool-down (429 if pressed again too soon).

---

# PART D: THE DATABASE

## D1. Which database, and where

- The database is **PostgreSQL** (a popular free relational database: data in tables, rows and columns).
- For this team it is **hosted on Supabase**. Supabase is a cloud service that runs a PostgreSQL database for you and gives you a web dashboard to look at it.
- The Spring Boot backend connects to it with **JDBC** (Java Database Connectivity: the standard Java way to talk to a SQL database) using the PostgreSQL driver (`org.postgresql:postgresql` in `pom.xml`).
- The code itself works with any PostgreSQL. **Which** database is used is decided only by the `DB_URL` setting. The `README.md` still describes a local Docker option (`docker-compose.yml`, image `postgres:16-alpine`) for offline work. The team docs (for example `docs/lostfound-qr-link.md` step 7) refer to the **Supabase Table Editor**. This guide did not open `.env`, so it does not show the actual address.

### Where the settings come from (names only)

**File:** `backend/src/main/resources/application.properties` (lines 5-13; the default value after each `:` is removed here on purpose)

```properties
spring.config.import=optional:file:.env[.properties],optional:file:backend/.env[.properties]

# ---------- PostgreSQL / JPA ----------
spring.datasource.url=${DB_URL:…}
spring.datasource.username=${DB_USERNAME:…}
spring.datasource.password=${DB_PASSWORD:…}
spring.jpa.hibernate.ddl-auto=update
spring.jpa.open-in-view=false
spring.jpa.properties.hibernate.jdbc.time_zone=UTC
```

- Line 5: Spring reads `backend/.env` (lines like `NAME=value`) as extra settings. The real `.env` is never committed (see the first line of `backend/.env.example`).
- Lines 8-10: `${DB_URL}` means "take the value of the variable `DB_URL`". So the JDBC address, the user name and the password come from `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.
- Line 11: `ddl-auto=update` (see D2).
- Line 12: `open-in-view=false`: the database connection is released when the service method ends (this is why some queries use `join fetch`).
- Line 13: times are saved in UTC.

Other names used by these features: `JWT_SECRET`, `JWT_EXPIRATION_MINUTES`, `FRONTEND_URL`, `BACKEND_URL`, `APP_TIMEZONE`, `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`, `CLOUDINARY_FOLDER`, `NTFY_ENABLED`, `NTFY_BASE_URL`, `UPLOAD_DIR`, `SCAN_DEBOUNCE_SECONDS`, `WEATHER_BASE_URL`, `WEATHER_GEOCODING_URL`, `LOSTFOUND_FOLLOWUP_CRON`, `LOSTFOUND_FOLLOWUP_DAYS`, `LOSTFOUND_IP_SALT`. Frontend: `NEXT_PUBLIC_API_URL`.

### Why a connection pooler?

- Opening a new database connection is slow, and a database can only keep a limited number of connections open at once.
- A **pool** keeps some connections open and **lends** them to requests, then takes them back.
- Spring Boot already has its own pool inside the app (**HikariCP**, about 10 connections by default).
- The **Supabase connection pooler** is a second pool in front of the database. Many app instances (every teammate's laptop, every deployed server) connect to the pooler, and the pooler shares a smaller number of real database connections among them. So the free database does not run out of connections. Supabase's pooler address also works on normal IPv4 networks.
- Simple picture: the pooler is like a receptionist who lets many visitors share a few meeting rooms.

## D2. JPA, Hibernate and ddl-auto=update

- **JPA** (Jakarta Persistence API) is the Java **standard** for mapping objects to tables (the annotations `@Entity`, `@Column`, `@Id`...).
- **Hibernate** is the **library that does the work**: it reads those annotations, writes the SQL and runs it over JDBC.
- **Spring Data JPA** sits on top: it creates repository objects from our interfaces and writes queries from method names.

**`spring.jpa.hibernate.ddl-auto=update`** ("DDL" = the SQL that creates tables):

- When the backend **starts**, Hibernate compares the entities with the tables in the database.
- A missing table is **created** (`CREATE TABLE`). A new field becomes a new column (`ALTER TABLE ... ADD COLUMN`).
- It **never deletes** tables or columns and does not rename them. Existing data stays.
- Example: when the QR link was added, `PetReport` got `lastFollowUpAt`, `resolvedReason` and `resolvedNote`. On the next start Hibernate added the columns `last_follow_up_at`, `resolved_reason`, `resolved_note` to `pet_reports`, and created the new table `pet_sightings`. No SQL script was needed.

### Field name -> column name

Spring Boot turns camelCase into snake_case. So `ageYears` -> `age_years`, `photoUrl` -> `photo_url`, `tagCode` -> `tag_code`, `scannedAt` -> `scanned_at`, `alertsEnabled` -> `alerts_enabled`.

Java type -> PostgreSQL type (what Hibernate 6 creates): `Long` + `IDENTITY` -> `bigint` generated identity; `String` with `length = 60` -> `varchar(60)`; `columnDefinition = "TEXT"` -> `text`; `Integer` -> `integer`; `Double` -> `double precision`; `boolean` -> `boolean`; `Instant` -> `timestamp with time zone`; `LocalDate` -> `date`; enum with `EnumType.STRING` -> `varchar`.

## D3. Every table used by these features

### `users` (entity `User.java`, shared with the whole app)

| Column | Type / rule |
| --- | --- |
| `id` | bigint, **primary key**, auto number |
| `full_name` | varchar(100), not null |
| `email` | varchar(150), not null, **unique** |
| `password_hash` | varchar(255), not null (BCrypt hash, never the real password) |
| `phone` | varchar(30) |
| `ntfy_topic` | varchar(60), not null, **unique** (the user's private alert topic) |
| `created_at` | timestamptz, not null |

### `pets` (entity `Pet.java`)

| Column | Type / rule |
| --- | --- |
| `id` | bigint, **primary key** |
| `owner_id` | bigint, not null, **foreign key -> users.id** |
| `name` | varchar(60), not null |
| `species` | varchar(40), not null |
| `breed` | varchar(60) |
| `age_years` | integer, not null |
| `photo_url` | varchar(600) (Cloudinary or /uploads link) |
| `owner_name` | varchar(100), not null |
| `owner_phone` | varchar(30), not null |
| `care_notes` | varchar(1000) |
| `alerts_enabled` | boolean, not null |
| `tag_code` | varchar(20), not null, **unique** (e.g. PET-7K2MNG) |
| `created_at` | timestamptz, not null |

### `scan_alerts` (entity `ScanAlert.java`)

| Column | Type / rule |
| --- | --- |
| `id` | bigint, **primary key** |
| `pet_id` | bigint, not null, **foreign key -> pets.id** |
| `scanned_at` | timestamptz, not null |
| `latitude`, `longitude` | double precision (only if the finder shared location) |
| `status` | varchar(12), not null: NEW / SEEN / RESOLVED |
| `notified` | boolean, not null (did ntfy accept the push?) |
| `user_agent` | varchar(300) |

### `pet_reports` (entity `PetReport.java`)

| Column | Type / rule |
| --- | --- |
| `id` | bigint, **primary key** |
| `reporter_id` | bigint, not null, **foreign key -> users.id ON DELETE CASCADE** |
| `type` | varchar(10), not null: MISSING / FOUND |
| `status` | varchar(10), not null: OPEN / RESOLVED |
| `pet_id` | bigint, **no foreign key** (on purpose) |
| `pet_name` | varchar(60) |
| `species` | varchar(40), not null |
| `breed` | varchar(60) |
| `color` | varchar(60), not null |
| `size_label` | varchar(10): SMALL / MEDIUM / LARGE |
| `gender` | varchar(10), not null: MALE / FEMALE / UNKNOWN |
| `approx_age_years` | integer |
| `description` | text, not null |
| `distinguishing_marks` | varchar(300) |
| `photo_url` | varchar(600) |
| `event_date` | date, not null (last seen / found) |
| `location_text` | varchar(200), not null |
| `latitude`, `longitude` | double precision |
| `contact_name` | varchar(100), not null |
| `contact_phone` | varchar(30), not null |
| `contact_email` | varchar(150) |
| `created_at`, `updated_at` | timestamptz, not null |
| `resolved_at` | timestamptz |
| `last_follow_up_at` | timestamptz |
| `resolved_reason` | varchar(20): FOUND_VIA_QR_SCAN / FOUND_OTHER_WAY / NO_LONGER_MISSING |
| `resolved_note` | varchar(300) |

Indexes: `idx_pet_reports_reporter`, `idx_pet_reports_type_status`, `idx_pet_reports_species`, `idx_pet_reports_created_at`.

### `pet_sightings` (entity `PetSighting.java`)

| Column | Type / rule |
| --- | --- |
| `id` | bigint, **primary key** |
| `pet_id` | bigint, not null, **no foreign key** |
| `report_id` | bigint, **no foreign key** (set while the pet had an open missing report) |
| `tag_code` | varchar(40), not null |
| `finder_name` | varchar(100) |
| `finder_phone` | varchar(30) |
| `finder_email` | varchar(150) |
| `message` | varchar(500), not null |
| `latitude`, `longitude` | double precision |
| `location_text` | varchar(200) |
| `client_ip_hash` | varchar(64) (salted SHA-256, never the raw IP) |
| `seen_by_owner` | boolean, not null |
| `created_at` | timestamptz, not null |

Indexes: `idx_pet_sightings_pet_created (pet_id, created_at)`, `idx_pet_sightings_report (report_id)`.

No other tables are used by these features. (Other tables in the same database, like vaccinations or communities, belong to teammates' modules.)

## D4. Foreign keys and what happens on delete

```text
users 1 ──< pets 1 ──< scan_alerts
  │
  └──< pet_reports        (reporter_id, ON DELETE CASCADE)

pet_reports.pet_id   -> just a number, no FK
pet_sightings.pet_id / report_id -> just numbers, no FK
```

| Action | What happens |
| --- | --- |
| Delete a pet (`DELETE /api/pets/{id}`) | JPA sees `cascade = CascadeType.REMOVE` on `Pet.scanAlerts`, so Hibernate first runs `DELETE FROM scan_alerts WHERE id = ?` for each alert, then `DELETE FROM pets WHERE id = ?`. This cascade is done **by Hibernate**, not by the database. Reports and sightings that mention this pet are **kept** (no FK), so the delete never fails. |
| Delete a report | Only that `pet_reports` row is removed. Sightings keep their `report_id` number. |
| Delete a user row | The database itself deletes that user's `pet_reports` (**ON DELETE CASCADE** from `@OnDelete`). `pets.owner_id` has no database cascade. Note: there is **no endpoint** in this branch that deletes a user. |

## D5. How one record travels

**Save example: creating a pet.**

1. JSON `{"name":"Luna","species":"Dog","ageYears":3,...}` -> `PetRequest` (DTO).
2. `PetService.create` -> `new Pet()`, `setOwner(user)`, `setTagCode("PET-7K2MNG")`, `setName("Luna")`, ...
3. `pets.save(pet)`: the pet has no id yet, so Hibernate runs an **INSERT**:
   `INSERT INTO pets (owner_id, name, species, breed, age_years, photo_url, owner_name, owner_phone, care_notes, alerts_enabled, tag_code, created_at) VALUES (?, ?, ...)`
   (`@PrePersist` filled `created_at` just before.)
4. PostgreSQL gives the new `id`. Hibernate puts it into `pet.id`.
5. `toResponse` -> `PetResponse` -> JSON back to the browser.

**Update example: editing a pet.** `find(owner, id)` loads the row (`SELECT`), `apply` changes the fields, `pets.save(pet)` sees an existing id and runs `UPDATE pets SET name = ?, ... WHERE id = ?`.

**Read example: the pet list.** `pets.findByOwnerOrderByCreatedAtDesc(owner)` -> `SELECT ... FROM pets WHERE owner_id = ? ORDER BY created_at DESC`. Each row becomes a `Pet` object, then a `PetResponse`.

## D6. "Central database": everyone sees the same data

- Every teammate's backend and every deployed copy reads its `DB_URL` from its own `.env`. When they all point to **the same Supabase project**, there is only **one** database.
- So when anyone registers, logs in, creates a pet, scans a tag or files a report, it becomes a **row** in that one database, and every developer can see it.
- Login itself does not write a row (it only reads `users` and creates a JWT). Registration writes a `users` row.

### How to look at the data in Supabase

1. Go to the Supabase website, sign in, and open the Pettis **project**.
2. In the left menu click **Table Editor**.
3. Choose the schema `public`, then a table: `users`, `pets`, `scan_alerts`, `pet_reports`, `pet_sightings`.
4. To find one pet: open `pets`, click **Filter**, choose column `tag_code`, "equals", and type the code (e.g. `PET-7K2MNG`). Note its `id`.
5. To find its scans: open `scan_alerts`, filter `pet_id` equals that id; sort by `scanned_at` descending. The newest row is the last scan; `notified` shows if ntfy worked.
6. Or use the **SQL Editor**:
   `select * from scan_alerts where pet_id = (select id from pets where tag_code = 'PET-7K2MNG') order by scanned_at desc;`
7. For Lost & Found: open `pet_reports` (filter `type` = MISSING, `status` = OPEN) and `pet_sightings` (filter `pet_id` or `report_id`).

## D7. Row level security (RLS), in one paragraph

**Row level security** is a PostgreSQL switch that decides, row by row, who may read or change data. Supabase cares about it because it also offers a public REST API that browsers can call directly with a public key; with RLS **on** and no rules ("policies"), that public API cannot see anything. This branch contains **no RLS statement** for `users`, `pets`, `scan_alerts`, `pet_reports` or `pet_sightings` (teammates' SQL scripts in `docs/sql/` turn it on for their own tables). Whether it is on for Junaid's tables can be checked in the Table Editor (each table shows an RLS badge). Either way, the Spring app keeps working: it connects with the database owner account from `DB_USERNAME`, and PostgreSQL does not apply RLS to a table's owner (unless `FORCE ROW LEVEL SECURITY` is set, which no script does). Our own security is done in Java instead (JWT + "only your own pet/report" checks).

---

# PART E: FULL WALKTHROUGHS

## E1. An owner registers a pet with a photo and gets the QR code

1. The owner opens `/register` (`frontend/src/app/register/page.js`) and submits. `AuthContext.register` sends **POST** `/api/auth/register` (public URL).
2. `AuthController.register` -> `AuthService.register`: checks the email is new, hashes the password with BCrypt, makes a private ntfy topic (`generateUniqueTopic`), `users.save(user)` -> **INSERT INTO users**. Returns `{token, user}` (token from `JwtService.generate`).
3. The browser stores the token in localStorage (`setToken`) and the user in `AuthContext`. The owner lands on `/dashboard`.
4. The owner clicks "+ Create Pet ID" -> `/pets/new` -> `PetForm`.
5. The owner drops a photo. `PetForm.uploadFile` checks type and 5 MB, then **POST** `/api/pets/photo` (multipart, with JWT).
6. `JwtAuthFilter` reads the token -> user. `PetController.uploadPhoto` -> `PhotoStorageService.store` -> `uploadToCloudinary`: builds the SHA-1 signature, **POST** `https://api.cloudinary.com/v1_1/{cloud}/image/upload`, gets `secure_url`, adds `c_fill,g_auto,w_600,h_600,q_auto,f_auto`. Returns `{url}`.
7. The form stores `photoUrl`. The live tag preview shows the photo.
8. The owner fills name, species, breed, age, owner name and phone, care notes, and keeps "Enable instant scan alerts" on. Clicks "Save & Generate QR".
9. `PetForm.handleSubmit` -> **POST** `/api/pets` with the JSON.
10. `PetController.create`: `@Valid` checks `PetRequest`. If something is wrong -> 400 `{message, fieldErrors}` and the red messages appear under the fields.
11. `PetService.create`: owner = current user, `generateUniqueTagCode()` -> e.g. `PET-7K2MNG` (checked with `existsByTagCode`), `apply`, `pets.save` -> **INSERT INTO pets**.
12. The response `PetResponse` includes `tagCode`, `publicUrl` (`FRONTEND_URL/pet/PET-7K2MNG`) and `qrUrl`.
13. The browser goes back to `/dashboard`. `load()` calls **GET** `/api/pets`; the new `PetCard` appears.
14. The card's `<img>` calls **GET** `/api/public/pets/PET-7K2MNG/qr`. `PublicPetController.qr` checks the tag exists, then `QrCodeService.generatePng(publicUrl, 360)` (ZXing) returns a PNG. The QR is visible.
15. "Download QR" gets the same image at 800 px as a file, ready to print on a collar tag.

## E2. A stranger scans the QR, the scan is saved and the owner gets an alert

1. The owner has subscribed to their topic in the ntfy app (shown on the dashboard's `NotificationCard`).
2. A stranger points a phone camera at the collar QR. The camera reads the text `FRONTEND_URL/pet/PET-7K2MNG` and opens it in the browser.
3. Next.js serves `frontend/src/app/pet/[tagCode]/page.js`. This page is outside `(app)`, so **no login** is asked.
4. The page calls **GET** `/api/public/pets/PET-7K2MNG` with `auth: false`. `SecurityConfig` allows `/api/public/**`.
5. `PublicPetController.info` -> `ScanService.publicInfo` -> `PetRepository.findByTagCodeWithOwner` (`SELECT ... JOIN users ... WHERE tag_code = ?`) -> `PublicPetResponse` (no email, no topic). The page shows "Hi, I'm Luna!", photo, owner name, phone and care notes.
6. The page then calls **POST** `/api/public/pets/PET-7K2MNG/scan`.
7. `PublicPetController.scan` -> `ScanService.recordScan`:
   - finds the pet,
   - debounce check (`findFirstByPetOrderByScannedAtDesc`): if a scan happened less than `SCAN_DEBOUNCE_SECONDS` ago, stop here with `duplicate = true`,
   - otherwise builds a `ScanAlert` (status NEW, user agent),
   - if `alertsEnabled`, calls `NotificationService.send(owner's ntfyTopic, "Pettis scan alert", "Luna's Smart Pet ID (PET-7K2MNG) was just scanned on <date, time> ...", FRONTEND_URL/dashboard, "dog,bell")`,
   - ntfy: **POST** `NTFY_BASE_URL/<topic>` with headers Title, Priority high, Tags, Click,
   - `alerts.save(alert)` -> **INSERT INTO scan_alerts** with `notified` true or false.
8. The owner's phone shows the push "Pettis scan alert". Tapping it opens the dashboard.
9. The public page shows "My owner has been alerted • Notification sent • <time>" (or "Scan recorded" if alerts are off or ntfy failed).
10. The stranger taps "Share my location". The phone asks permission. Then **POST** `/api/public/pets/PET-7K2MNG/location` with `{latitude, longitude}`.
11. `ScanService.attachLocation` puts the coordinates on the newest scan (**UPDATE scan_alerts**) and sends a second ntfy "Pettis location shared" with a Google Maps link.
12. On the dashboard (which refreshes every 10 s), `ScanAlertsPanel` shows "Luna's tag was scanned", the time, "Owner notified via ntfy" and "View shared location". The owner can press "Mark seen" or "Resolve" (**PATCH** `/api/alerts/{id}/status`).
13. In Supabase, `scan_alerts` has a new row with that `pet_id`.

## E3. A missing pet: report, search, compare, weather, and the QR link

**Owner reports the pet missing**

1. On the dashboard the pet card shows "Report missing" (`LostFoundPetStatus` -> `ReportPetLink`, because `GET /api/lost-found/pets/missing-ids` did not include this pet).
2. The link opens `/lost-found/new?type=MISSING&petId=<id>`. `PetReportForm` loads **GET** `/api/pets` and fills name, species, breed, age and photo from the pet.
3. The owner adds color, description, last-seen date, area ("Mirpur 10, Dhaka"), taps "Use my current location" for coordinates, and contact name and phone.
4. Optional: "Check search conditions" -> **GET** `/api/lost-found/weather?lat=..&lng=..` -> `PetReportController.weather` -> `LostFoundWeatherService.forCoordinates` -> cache or Open-Meteo `/forecast` -> `WeatherAdviceCard` shows GOOD/CAUTION/POOR, reasons, tips and the best 2-hour window.
5. Submit: `validate(form)` in the browser, then **POST** `/api/lost-found/reports`.
6. `PetReportController.create` (`@Valid PetReportRequest`) -> `PetReportService.create`: max 20 open reports, `apply` (date not in the future, both coordinates, `petId` is my own pet via `pets.findByIdAndOwner`), `ensureOnlyOpenMissing` (only one open missing report per pet) -> **INSERT INTO pet_reports** (type MISSING, status OPEN).
7. The detail page `/lost-found/{id}` opens and loads the report, weather and matches separately.
8. Back on the dashboard, the pet card now shows the red **MISSING** badge.

**Someone searches the board and compares**

9. Another logged-in user opens `/lost-found`, clicks the "Found" or "Missing" tab, types "brown" and picks species "Dog". After 350 ms: **GET** `/api/lost-found/reports?type=MISSING&q=brown&species=Dog&status=OPEN&page=0&size=12`.
10. `PetReportService.search` builds a `Specification` (type, status, species, text LIKE), `findAll(spec, PageRequest)` -> `SELECT ... WHERE ... ORDER BY created_at DESC LIMIT 12` + `COUNT(*)`. Each row -> `PetReportSummary` (phone masked, no email).
11. With "Near me" on, the browser's GPS position and radius are added; the backend filters by a box in SQL, then by exact haversine distance in Java, and sorts nearest first.
12. On a FOUND report's detail page, **GET** `/api/lost-found/reports/{id}/matches` runs `findMatchCandidates` + `scoreMatch` and lists up to 5 likely MISSING reports with a score and reasons ("Same color: brown", "Found 2 days after last seen", "1.8 km apart").
13. The user ticks two cards and clicks "Compare (2)" -> `/lost-found/compare?ids=12,15` -> **GET** `/api/lost-found/compare?ids=12,15` -> `PetReportService.compare` -> `compareFields`. `CompareTable` shows MATCH/DIFFERENT/UNKNOWN per row.
14. The detail page also shows **GET** `/api/lost-found/reports/{id}/weather` (`forReport`: coordinates, or geocoding of "Mirpur 10" first). The full contact (name, phone, email) is shown only here, to logged-in users.

**The QR scan of the missing pet (present in this branch)**

15. A stranger finds the dog and scans its collar. `/pet/PET-7K2MNG` opens. Steps 4-9 of E2 happen exactly as before: a `scan_alerts` row and the ntfy "Pettis scan alert".
16. At the same time `LostFoundScanBanner` calls **GET** `/api/public/lost-found/by-tag/PET-7K2MNG` -> `LostFoundScanLinkService.missingStatusByTag` -> `openMissingReport` finds the OPEN MISSING report filed by the owner -> `{missing: true, photo, description, missingSince, lastSeenLocationText}`.
17. The page shows the red banner "Luna has been reported MISSING" with Call owner, Text owner, WhatsApp owner (international numbers only), "Send my location to the owner" and "I found this pet".
18. The finder taps "Send my location to the owner". The browser gets GPS and sends **POST** `/api/public/lost-found/by-tag/PET-7K2MNG/sighting` with the default message and coordinates (`website` empty).
19. `LostFoundScanLinkService.submitSighting`: honeypot OK -> `validate` -> `hashIp` with `LOSTFOUND_IP_SALT` -> rate limiter OK -> find pet and open report -> **INSERT INTO pet_sightings** (`report_id` set, `seen_by_owner` false) -> `notifyOwner` -> ntfy "Someone found Luna!" with the area and a Google Maps link, click -> `FRONTEND_URL/lost-found/{reportId}#activity`.
20. The finder sees "Thank you. The owner has been notified."
21. The owner taps the push. The report opens on the **Activity** tab: `LostFoundActivityTab` -> **GET** `/api/lost-found/reports/{id}/activity` -> timeline with the SCAN (from `scan_alerts`, read-only) and the SIGHTING (with the finder's message, and contact if given). The sightings are now marked seen.
22. After getting the pet back, the owner clicks "Mark reunited". `LostFoundResolveDialog` -> **PATCH** `/api/lost-found/reports/{id}/resolved` `{resolved: true}`. With no reason given, `defaultResolvedReason` sees a scan/sighting after the report was created -> `FOUND_VIA_QR_SCAN`. The report becomes RESOLVED with `resolved_at` and `days_missing`.
23. The MISSING badge disappears from the pet card, and the next QR scan shows no red banner (the status endpoint is never cached).
24. If nothing had happened for 3 days, the daily `LostFoundFollowUpScheduler` would have sent "No new sightings for Luna in 3 days" with tips and the weather level.

---

# PART F: QUICK REVISION AND VIVA PREPARATION

## F1. One-page cheat sheet

### Module 1: Smart Pet ID with Scan Alerts (5 key files)

| File | What it does |
| --- | --- |
| `backend/.../service/PetService.java` | Create/edit/delete pets, unique tag code `PET-XXXXXX`, "only my pets" (404), builds public and QR URLs |
| `backend/.../service/ScanService.java` | Public info, record scan (debounce, save, ntfy), location share, owner alerts and summary |
| `backend/.../controller/PublicPetController.java` | Public endpoints: info, scan, location, QR PNG (no login) |
| `backend/.../service/PhotoStorageService.java` + `QrCodeService.java` + `NotificationService.java` | The three external pieces: Cloudinary signed upload, ZXing QR, ntfy push |
| `frontend/src/app/pet/[tagCode]/page.js` | The page a finder sees; triggers the scan and location share |

Also: `PetController`, `AlertController`, `PetForm.js`, `PetCard.js`, `ScanAlertsPanel.js`, `dashboard/page.js`, `Pet.java`, `ScanAlert.java`.

### Module 2: Lost & Found (5 key files)

| File | What it does |
| --- | --- |
| `backend/.../service/PetReportService.java` | Create/edit rules, search (filters, paging, near me), match score, compare, privacy summary |
| `backend/.../controller/PetReportController.java` | All `/api/lost-found` endpoints (login required) |
| `backend/.../service/LostFoundWeatherService.java` | Open-Meteo call, 15-minute cache, GOOD/CAUTION/POOR advisory |
| `frontend/src/app/(app)/lost-found/page.js` | Board: tabs, search, filters, near me, compare picker |
| `frontend/src/components/lostfound/PetReportForm.js` | Report form, client validation, photo upload, weather check |

### The link (5 key files)

| File | What it does |
| --- | --- |
| `backend/.../service/LostFoundScanLinkService.java` | Missing status by tag, sightings (honeypot, validation, rate limit, IP hash), activity timeline, resolve reason |
| `backend/.../controller/LostFoundPublicController.java` | Public `/api/public/lost-found/by-tag/...` endpoints |
| `backend/.../service/LostFoundFollowUpScheduler.java` | Daily "no new sightings" ntfy reminder |
| `frontend/src/components/lostfound/LostFoundScanBanner.js` | Red MISSING banner and quick actions on the public QR page |
| `frontend/src/components/lostfound/LostFoundActivityTab.js` | Owner's timeline of scans and sightings |

### Endpoint summary

| Method | URL | Login | Purpose |
| --- | --- | --- | --- |
| GET | `/api/pets` | yes | my pets |
| GET | `/api/pets/{id}` | yes | one of my pets |
| POST | `/api/pets` | yes | create pet |
| PUT | `/api/pets/{id}` | yes | replace pet details |
| DELETE | `/api/pets/{id}` | yes | delete pet (and its scan alerts) |
| POST | `/api/pets/photo` | yes | upload photo |
| GET | `/api/alerts?limit=` | yes | recent scan alerts |
| PATCH | `/api/alerts/{id}/status` | yes | change alert status |
| GET | `/api/dashboard/summary` | yes | stats |
| POST | `/api/notifications/test` | yes | test ntfy push |
| GET | `/api/public/pets/{tag}` | no | public pet info |
| POST | `/api/public/pets/{tag}/scan` | no | record scan + alert |
| POST | `/api/public/pets/{tag}/location` | no | share finder location |
| GET | `/api/public/pets/{tag}/qr` | no | QR PNG |
| GET | `/api/lost-found/reports` | yes | search |
| GET | `/api/lost-found/reports/mine` | yes | my reports |
| GET / PUT / DELETE | `/api/lost-found/reports/{id}` | yes | read / replace / delete |
| POST | `/api/lost-found/reports` | yes | create report |
| PATCH | `/api/lost-found/reports/{id}/resolved` | yes | reunited / reopen |
| GET | `/api/lost-found/reports/{id}/matches` | yes | likely matches |
| GET | `/api/lost-found/compare?ids=` | yes | compare 2-3 |
| GET | `/api/lost-found/reports/{id}/weather` | yes | weather at report |
| GET | `/api/lost-found/weather?lat&lng` | yes | weather at point |
| POST | `/api/lost-found/photo` | yes | report photo |
| GET | `/api/lost-found/reports/{id}/activity` | yes | owner timeline |
| GET | `/api/lost-found/pets/missing-ids` | yes | MISSING badge |
| GET | `/api/lost-found/pets/{petId}/open-missing-report` | yes | badge link |
| POST | `/api/lost-found/follow-up/run` | yes | reminder now |
| GET | `/api/public/lost-found/by-tag/{tag}` | no | is pet missing? |
| POST | `/api/public/lost-found/by-tag/{tag}/sighting` | no | finder message |

## F2. Glossary

| Term | Meaning |
| --- | --- |
| `@RestController` | Marks a class whose methods answer HTTP requests with JSON |
| `@RequestMapping` / `@GetMapping` / `@PostMapping` / `@PutMapping` / `@PatchMapping` / `@DeleteMapping` | Connect a URL + HTTP method to a Java method |
| `@PathVariable` | Takes a value from the URL path, like `{id}` |
| `@RequestParam` | Takes a value from the query string, like `?limit=10` |
| `@RequestBody` | Turns the JSON body into a Java object (DTO) |
| `@Valid` | Runs the validation rules on that DTO before the method |
| `@AuthenticationPrincipal` | Gives the method the logged-in `User` |
| `@Service` | A class with business logic, created once by Spring |
| `@Transactional` | All database work in the method succeeds or fails together |
| `@Entity`, `@Table`, `@Column`, `@Id` | Map a class to a table and fields to columns |
| `@ManyToOne` / `@OneToMany` / `@JoinColumn` | Relationships between tables (foreign keys) |
| `@Enumerated(EnumType.STRING)` | Store an enum as its name (text) |
| `@PrePersist` / `@PreUpdate` | Code that runs right before INSERT / UPDATE |
| `@Scheduled(cron = ...)` | Run a method automatically at set times |
| `@RestControllerAdvice` + `@ExceptionHandler` | Catch errors and turn them into the `{message, fieldErrors}` JSON |
| `JpaRepository` | Ready-made save/find/delete for an entity |
| `Specification` | A WHERE clause built step by step from optional filters |
| `Pageable` / `PageRequest` | LIMIT + OFFSET + ORDER BY for pages of results |
| Dependency injection | Spring creates objects and passes them into constructors (e.g. `PetController(PetService pets, ...)`) |
| Lombok | Library that writes getters/setters for us (`@Getter`, `@Setter`) |
| BCrypt | A slow, salted way to hash passwords so they cannot be read back |
| CORS | Browser rule; the backend lists which frontend addresses may call it |
| Stateless | The server keeps no session; each request carries its JWT |
| `useState`, `useEffect` | React tools: keep values on screen / run code when the page loads or a value changes |
| localStorage | Small key/value storage in the browser that survives a refresh |
| Debounce | Wait a short time and ignore repeats (search typing 350 ms; scans `SCAN_DEBOUNCE_SECONDS`) |
| Honeypot | Hidden form field that only bots fill, used to ignore spam |
| Rate limit | Max number of actions per time window (429 when exceeded) |
| Haversine | Formula for distance between two GPS points on Earth |
| Geocoding | Turning a place name into coordinates |
| Multipart | Request format used to upload files |
| ZXing | Java library that makes QR codes |
| ntfy | Free push-notification service using topics |
| Open-Meteo | Free weather API, no key |
| Cloudinary | Image hosting and on-the-fly optimisation service |
| Supabase | Cloud host for PostgreSQL with a web dashboard |
| Connection pool / pooler | Shares a few open database connections among many requests/apps |

## F3. 20 likely teacher questions, with short answers

1. **Why does the QR page not need login?**
   A stranger who finds a pet has no Pettis account. `SecurityConfig` permits `/api/public/**`, and the page `/pet/[tagCode]` is outside the protected `(app)` folder. The public answer (`PublicPetResponse`) has no account data, only what the owner chose to show.

2. **What exactly is inside the QR code?**
   Just a URL: `FRONTEND_URL/pet/{tagCode}`, made by `PetService.publicUrl`. `QrCodeService` (ZXing) draws it as a PNG on every request; the image is not stored.

3. **How is the tag code made unique?**
   `generateUniqueTagCode` builds `PET-` + 6 characters with `SecureRandom` from a set without 0/O/1/I, and repeats while `existsByTagCode` is true. The column also has a UNIQUE constraint.

4. **Why is the Cloudinary upload signed?**
   So only our backend can upload into our account. The signature is SHA-1 of `folder` + `timestamp` + `CLOUDINARY_API_SECRET`. The secret never leaves the server; Cloudinary recomputes and compares. The timestamp stops old signatures from being reused.

5. **How are photos optimised?**
   After upload, the URL gets `c_fill,g_auto,w_600,h_600,q_auto,f_auto`, so Cloudinary serves a 600x600 smart crop with automatic quality and format.

6. **What happens if Cloudinary is not configured or fails?**
   `PhotoStorageService` saves the file in `UPLOAD_DIR` and returns `BACKEND_URL/uploads/<uuid>.<ext>`; `WebConfig` serves that folder.

7. **What happens if ntfy is down?**
   `NotificationService.send` catches the error (3 s / 5 s timeouts) and returns false. The scan is still saved with `notified = false`, the dashboard says "Notification not delivered", and the finder's page still works.

8. **How does the owner receive alerts without an API key?**
   At registration each user gets a random private topic (`pettis-` + 14 characters). The owner subscribes to it in the ntfy app. The backend POSTs to `NTFY_BASE_URL/<topic>`.

9. **How do you stop many alerts when someone refreshes the page?**
   Debounce in `ScanService.recordScan`: a new scan within `SCAN_DEBOUNCE_SECONDS` of the last one is not saved and does not alert (`duplicate = true`). Also, GET `/api/public/pets/{tag}` never records a scan, and the owner's preview (`?preview=1`) skips the scan.

10. **Why do we use DTOs instead of returning entities?**
    To control exactly what goes in and out. Input DTOs carry validation and do not let the client set `id`, `owner` or `tagCode`. Output DTOs hide private data (no password hash, no ntfy topic, masked phone in lists) and avoid loading lazy relations by accident.

11. **What is the difference between PUT and PATCH here?**
    PUT `/api/pets/{id}` and PUT `/api/lost-found/reports/{id}` send the **whole** object and every field is overwritten (`apply`). PATCH `/api/alerts/{id}/status` changes **only** the status, and PATCH `/reports/{id}/resolved` changes only the resolved fields.

12. **What happens if I try to edit another user's pet or report?**
    `findByIdAndOwner` / `findByIdAndReporter` find nothing, so the answer is 404 "Pet not found" / "Report not found". 404 instead of 403 hides whether the id exists.

13. **How does Lost & Found avoid showing private contact details?**
    Lists use `PetReportSummary`: masked phone (`maskPhone`), no email, no coordinates. Full contact is only in the detail response for logged-in users. The public QR banner returns no contact at all. The finder's IP is stored only as a salted hash, and the ntfy body leaves out the finder's phone and email.

14. **How does the match score work?**
    Same species is required. Then weighted parts: color 25, date 20, breed 15, distance 15, size 10, keywords 10, gender 5. Parts that cannot be compared are skipped and the result is rescaled to 0-100. Only 30+ is shown, top 5, with reasons.

15. **How does the weather advisory decide GOOD, CAUTION or POOR?**
    From Open-Meteo current and hourly data. POOR: thunderstorm, heavy rain, wind > 40 km/h, feels like < 5 °C or > 38 °C. CAUTION: rain chance > 50%, wind > 25 km/h, feels like < 10 °C or > 33 °C. Otherwise GOOD. It also suggests the best 2-hour window in the next 24 hours.

16. **Why is there a weather cache?**
    To be polite to a free API and fast for users: results are kept 15 minutes per coordinates rounded to 2 decimals (about 1 km), up to 500 entries. A failure returns `available = false`, never an error page.

17. **Where is the data stored?**
    In PostgreSQL, in the tables `users`, `pets`, `scan_alerts`, `pet_reports`, `pet_sightings`. The team's database is hosted on Supabase; the address comes from `DB_URL`. Photos are on Cloudinary (only their URL is in the database). QR images are not stored at all.

18. **What does `ddl-auto=update` do?**
    At startup Hibernate compares the entities with the database and creates missing tables and columns. It never drops or renames anything, so data is safe. That is how `pet_sightings` and the new `pet_reports` columns appeared without a SQL script.

19. **Why Supabase instead of a local PostgreSQL? How can all teammates see the same data?**
    With a local database each laptop has its own separate data. With one Supabase project, every teammate's backend and every deployed copy uses the same `DB_URL`, so a pet created on one laptop is visible to everyone, and anyone can check rows in the Supabase Table Editor. The pooler lets many apps share a limited number of connections. (Local Docker PostgreSQL is still possible for offline work.)

20. **How does a scan of a missing pet's QR connect to Lost & Found?**
    The normal scan still runs (scan row + ntfy). In addition `LostFoundScanBanner` asks `GET /api/public/lost-found/by-tag/{tag}`; if the owner has an OPEN MISSING report for that pet, a red banner appears with call/text/WhatsApp/location buttons and an "I found this pet" form. A sighting is saved in `pet_sightings` and the owner gets "Someone found {pet}!" linking to the report's Activity tab, which merges scans and sightings.

### Extra questions you might get

- **How does the backend know who is logged in?** `JwtAuthFilter` reads `Authorization: Bearer <token>`, `JwtService` checks the signature and expiry and reads the email, the user is loaded and given to `@AuthenticationPrincipal User user`.
- **Where is the token kept in the browser?** In localStorage under `pettis_token`; `api()` adds it to every request; a 401 clears it and sends the user to `/login`.
- **What stops spam on the public sighting form?** The honeypot field `website`, validation, and a rate limit of 5 per tag per device and 20 per device per hour (429).
- **Can a pet have two open missing reports?** No. `ensureOnlyOpenMissing` refuses with 400 on `petId`, so the QR banner always points to one report.
- **Why does `pet_reports.pet_id` have no foreign key?** So deleting a pet never fails because of an old report; the report keeps its own copy of name, species, photo, etc.
- **Is the code tested?** Yes, unit tests exist in `backend/src/test/java/com/pettis/` (`LostFoundUnitTests`, `LostFoundScanLinkUnitTests`, `SmokeUnitTests`) and `frontend/tests/lostFoundLinks.test.mjs`. The weather and sighting services accept a fake clock and a fake HTTP fetcher so tests never touch the network.
