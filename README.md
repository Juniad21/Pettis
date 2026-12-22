# Pettis: All-in-One Pet Care Platform

CSE471 System Analysis and Design | Group 4 | Lab Section 12 | Fall 2026

| ID | Name | Module 1 feature |
|----|------|------------------|
| 23301581 | H.M. Junaid Rahman | Smart Pet ID with Scan Alerts |
| 23201371 | Moinuddin Zarif | Vaccination Tracking and Reminders |
| 23201388 | Anik Paul | Digital Health Records |
| 23201381 | Pronoy Paul | Multilingual Educational Resources |
| 23201619 | Mashia Khandokar Moune | AI Pet Assistant |

## Tech stack

- **Frontend:** Next.js 14 (JavaScript, App Router) + Tailwind CSS
- **Backend:** Java 17 + Spring Boot 3 (REST API, Spring Security + JWT)
- **Database:** PostgreSQL via Spring Data JPA / Hibernate
- **External APIs:** Cloudinary (photos), ntfy.sh (scan alerts), more added per stage

## Project structure

```
pettis/
├── backend/            Spring Boot REST API
│   ├── pom.xml
│   ├── .env.example    copy to backend/.env
│   └── src/main/java/com/pettis/
│       ├── common/       settings, security, errors, notifications, limits, photo storage
│       ├── demo/         demo data
│       └── <feature>/    controller, service, repository, model, dto, exception, external
├── frontend/           Next.js app
│   └── src/
│       ├── app/          thin route files, one per web address
│       ├── features/     one folder per feature: components, api, hooks, utils, external
│       ├── components/   the menu (nav/) and shared building blocks (ui/)
│       └── lib/          API client, login state, shared helpers
├── docs/               feature map, API and feature notes
└── docker-compose.yml  local PostgreSQL
```

## Find the code of a feature

The code is grouped by feature, not by type. Open `com.pettis.<feature>` in the backend and `features/<feature>` in the
frontend to see everything that belongs together. [docs/FEATURE_MAP.md](docs/FEATURE_MAP.md) lists every feature with its
owner, folders, pages, tables, endpoints and external services.

## Getting started

### 1. Prerequisites

Java 17+, Maven 3.9+, Node 18+ and PostgreSQL 14+ (or Docker).

### 2. Database

Easiest with Docker:

```bash
docker compose up -d
```

Or create it by hand: `createdb -U postgres pettis`. Tables are created automatically on first start (`ddl-auto=update`).

### 3. Backend

```bash
cd backend
cp .env.example .env        # then edit values (Windows: copy .env.example .env)
mvn spring-boot:run
```

API runs on http://localhost:8080. Run the unit tests with `mvn test`.

### 4. Frontend

```bash
cd frontend
cp .env.local.example .env.local
npm install
npm run dev
```

App runs on http://localhost:3000. Register an account, then log in.

## External API configuration

Every key is optional. The app never crashes if one is missing.

| Service | Variables (backend/.env) | If left empty |
|---------|--------------------------|----------------|
| Cloudinary | `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | Photos are saved to `backend/uploads/` and served locally |
| ntfy.sh | `NTFY_ENABLED`, `NTFY_BASE_URL` | Needs no key. Set `NTFY_ENABLED=false` to turn alerts off; scans are still logged |

### Scan alerts with ntfy (no signup)

Each user gets a private random topic at registration (shown on the dashboard).
1. Install the free **ntfy** app (Android/iOS) or open `https://ntfy.sh/<your-topic>` in a browser tab.
2. Subscribe to your topic.
3. Press **Send test alert** on the dashboard, then scan a pet QR code.

### Testing the QR code on a phone

A phone cannot open `localhost`, so the backend finds an address that works (`SiteAddress.java`), in this order:

1. `FRONTEND_URL` (or `APP_PUBLIC_BASE_URL`), when it is a real website address. Use this for tags you print.
2. The tunnel that is running now: `powershell -ExecutionPolicy Bypass -File .\start-tunnel.ps1`. Works from any phone.
3. The Wi-Fi address of this computer. Works for a phone on the same Wi-Fi, with nothing to set up.

Nothing has to be restarted. The tunnel gets a new address every time, so a printed tag stops working when it stops.
The "Share my location" button needs HTTPS on most phones: use the tunnel for that part.

## REST API (Stage 1)

| Method | Path | Auth | Purpose |
|--------|------|------|---------|
| POST | `/api/auth/register` | public | Create account, returns JWT |
| POST | `/api/auth/login` | public | Log in, returns JWT |
| GET | `/api/auth/me` | JWT | Current user |
| GET/POST | `/api/pets` | JWT | List / create pets |
| GET/PUT/DELETE | `/api/pets/{id}` | JWT | Read / update / delete a pet |
| POST | `/api/pets/photo` | JWT | Upload photo (Cloudinary) |
| GET | `/api/alerts` | JWT | Recent scan alerts |
| PATCH | `/api/alerts/{id}/status` | JWT | Mark NEW / SEEN / RESOLVED |
| GET | `/api/dashboard/summary` | JWT | Dashboard counters |
| POST | `/api/notifications/test` | JWT | Send a test ntfy alert |
| GET | `/api/public/pets/{tagCode}` | public | Finder page data (no alert) |
| POST | `/api/public/pets/{tagCode}/scan` | public | Record scan + alert owner |
| POST | `/api/public/pets/{tagCode}/location` | public | Finder shares location |
| GET | `/api/public/pets/{tagCode}/qr` | public | QR code PNG |

## Git workflow

Each member builds their feature on a branch named `feature/<n>-<name>`, opens a pull request into `main`, and merges
it before the next member starts. See the stage guides in the team chat.
