# Vaccinations API (Stage 2)

Vaccination records for a user's pets, with email reminders through an external email API (Brevo by default; Resend and SendGrid also supported).

- Base path: `/api/vaccinations`
- Every endpoint needs `Authorization: Bearer <JWT>` (from `/api/auth/login`). No token returns **401** `{"message":"Authentication required"}`.
- A pet or record that belongs to another user returns **404**, never 403.
- Dates are plain `YYYY-MM-DD` strings. "Today" is today in the app timezone (`APP_TIMEZONE`, default `Asia/Dhaka`).
- Errors use the same body as the rest of the API: `{"message": "...", "fieldErrors": {"field": "..."}}`.

## The record object (`VaccinationResponse`)

```json
{
  "id": 12,
  "petId": 3,
  "petName": "Snow",
  "petPhotoUrl": "https://res.cloudinary.com/.../snow.jpg",
  "vaccineName": "Rabies",
  "vaccinatedOn": "2026-03-01",
  "nextDueOn": "2027-03-01",
  "daysUntilDue": 365,
  "dueStatus": "UPCOMING",
  "certificateUrl": null,
  "notes": "City Vet Clinic, batch 44A",
  "reminderEnabled": true,
  "reminderDaysBefore": 7,
  "reminderSent": false
}
```

| Field | Meaning |
| --- | --- |
| `daysUntilDue` | Whole days from today to `nextDueOn`. `null` with no due date, negative when overdue. |
| `dueStatus` | `NONE` (no due date), `OVERDUE` (before today), `DUE_SOON` (today to 30 days ahead), `UPCOMING` (more than 30 days ahead). |
| `reminderSent` | `true` once the reminder email for the current `nextDueOn` has been sent. Changing the due date resets it. |

## Endpoints

### `GET /api/vaccinations?petId=`
Lists the user's records, newest dose first. `petId` is optional; with it, only that pet's records (404 if the pet is not yours).

Response `200`: `[VaccinationResponse, ...]`

### `GET /api/vaccinations/upcoming?limit=5`
Records with `nextDueOn` today or later, soonest first. `limit` defaults to 5 (max 50).

Response `200`: `[VaccinationResponse, ...]`

### `GET /api/vaccinations/email-status`
Whether reminder emails can be sent. Never returns the API key.

```json
{ "provider": "brevo", "configured": false, "senderEmail": null }
```

### `GET /api/vaccinations/{id}`
Response `200`: `VaccinationResponse`. `404` if not found or not yours.

### `POST /api/vaccinations`
Creates a record. Response `201`: `VaccinationResponse`.

```json
{
  "petId": 3,
  "vaccineName": "Rabies",
  "vaccinatedOn": "2026-03-01",
  "nextDueOn": "2027-03-01",
  "certificateUrl": null,
  "notes": "City Vet Clinic",
  "reminderEnabled": true,
  "reminderDaysBefore": 7
}
```

Rules (`400` with a message when broken):
- `petId`, `vaccineName` (max 100) and `vaccinatedOn` are required. `notes` max 500, `certificateUrl` max 600.
- `vaccinatedOn` cannot be in the future.
- `nextDueOn` is optional but must be after `vaccinatedOn`.
- `reminderEnabled: true` requires `nextDueOn`.
- `reminderDaysBefore` is 1 to 30, default 7.

### `PUT /api/vaccinations/{id}`
Same body and rules as POST. Response `200`: `VaccinationResponse`.

### `DELETE /api/vaccinations/{id}`
Response `204`, no body. Deleting a **pet** also deletes its vaccination records (database `ON DELETE CASCADE`).

### `POST /api/vaccinations/certificate`
Multipart upload with one field named `file`. Images only: JPG, PNG, WEBP or GIF, max 5 MB. Uses the same storage as pet photos (Cloudinary, or local `/uploads` if Cloudinary is not set). Cloudinary URLs are not cropped.

```
curl -H "Authorization: Bearer $TOKEN" -F "file=@certificate.jpg" http://localhost:8080/api/vaccinations/certificate
```

Response `200`: `{ "url": "https://res.cloudinary.com/<cloud>/image/upload/q_auto,f_auto/v1/.../certificate.jpg" }`

Put the returned `url` in `certificateUrl` when you create or update the record.

### `POST /api/vaccinations/{id}/send-reminder`
Sends this record's reminder email to the logged-in user right now (demo / test button). It does **not** mark the reminder as sent, so the scheduled reminder still goes out. Always `200` (except 404 for a record that is not yours); check `sent`.

```json
{ "sent": false, "message": "API key rejected by Brevo (HTTP 401). Check EMAIL_API_KEY in backend/.env." }
```

On failure `message` says why in plain words (see "Failure messages" below). It never contains the API key.

### `POST /api/vaccinations/reminders/run`
Runs the reminder check now for the current user's records only. A record is due when `reminderEnabled` is on, today is within `reminderDaysBefore` days of `nextDueOn` (and `nextDueOn` is not in the past), and no reminder has been sent yet for that due date. Each due record is emailed once; running again sends nothing new.

```json
{ "checked": 2, "sent": 1, "message": "1 of 2 due reminder(s) emailed. Last error: Sender email is not verified in Brevo. ..." }
```

`checked` is how many records were due; `sent` is how many emails the provider accepted. `message` summarises the run (`"No reminders are due right now."` when nothing is due) and, if any email failed, ends with the last failure reason. A record is only marked as reminded when its email was accepted, so failed ones are retried on the next run.

### Failure messages

| `message` starts with | Cause |
| --- | --- |
| `Email API key or sender email is not set` | `EMAIL_API_KEY` or `EMAIL_SENDER_EMAIL` is empty. No HTTP call is made. |
| `EMAIL_PROVIDER "..." is not supported` | Provider is not `brevo`, `resend` or `sendgrid`. No HTTP call is made. |
| `API key rejected by <Provider>` | Provider returned 401/403. |
| `Brevo blocked this IP; ...` | Brevo's Authorised IPs feature rejected the server's IP address. |
| `Sender email is not verified in <Provider>` | 400/403/422 mentioning the sender, from address or an unverified domain. |
| `Could not reach <Provider>` | Timeout (3 s connect, 8 s read), DNS failure or no connection. |
| `<Provider> rate limit or daily quota reached` | 429. |
| `<Provider> account has no email credits left` | 402 or a message about credits. |
| `<Provider> rejected the email (HTTP n): ...` | Anything else, with the provider's own short message. |

See [email-setup.md](email-setup.md) for fixes.

## Scheduled reminders

`ReminderScheduler` runs the same check for all users every day at `REMINDER_CRON` (default `0 0 8 * * *`, 08:00 in the app timezone) and logs the same summary `message` (including the last failure reason).

## Configuration (`backend/.env`)

| Variable | Default | Notes |
| --- | --- | --- |
| `EMAIL_PROVIDER` | `brevo` | `brevo`, `resend` or `sendgrid` |
| `EMAIL_API_KEY` | empty | Empty disables sending (the dashboard shows "Email API not configured"). |
| `EMAIL_SENDER_EMAIL` | empty | Must be a sender verified with the provider. |
| `EMAIL_SENDER_NAME` | `Pettis` | |
| `REMINDER_CRON` | `0 0 8 * * *` | Spring cron (seconds first). |

Values are trimmed. On startup the backend logs one line such as
`Email service: provider=brevo, configured=true, senderEmailSet=true` (never the key).

Never commit `backend/.env`. Step-by-step setup: [email-setup.md](email-setup.md).
