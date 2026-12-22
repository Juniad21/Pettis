# Health Records API (Stage 3)

Digital pet health records: medical history, allergies, treatments and veterinary visits, with an optional PDF or image attachment per record.

- Base path: `/api/health-records`
- Every endpoint needs `Authorization: Bearer <JWT>` (from `/api/auth/login`). No token returns **401** `{"message":"Authentication required"}`.
- A pet or record that belongs to another user returns **404**, never 403. Creating a record for someone else's pet is also a 404 (`"Pet not found"`).
- Dates are plain `YYYY-MM-DD` strings. "Today" is today in the app timezone (`APP_TIMEZONE`, default `Asia/Dhaka`).
- Errors use the same body as the rest of the API: `{"message": "...", "fieldErrors": {"field": "..."}}`. Unlike Stage 2, the service rules below also fill `fieldErrors`, so the form can show each message under its input.

## The record object (`HealthRecordResponse`)

```json
{
  "id": 21,
  "petId": 3,
  "petName": "Bruno",
  "petPhotoUrl": "https://res.cloudinary.com/.../bruno.jpg",
  "type": "VET_VISIT",
  "title": "Annual health check-up",
  "recordDate": "2026-09-15",
  "details": "Weight 34 kg. Heart, lungs and joints normal.",
  "severity": null,
  "vetName": "Dr. Farhana Akter",
  "clinicName": "Dhaka Pet Care Clinic",
  "diagnosis": "Healthy; about 2 kg overweight",
  "treatment": "Reduce food by 10% and add a daily walk",
  "medication": null,
  "followUpDate": "2027-03-15",
  "daysUntilFollowUp": 101,
  "followUpDone": false,
  "attachmentUrl": "http://localhost:8080/uploads/3f2c...e1.pdf",
  "createdAt": "2026-12-04T08:15:30.120Z",
  "updatedAt": "2026-12-04T08:15:30.120Z"
}
```

| Field | Meaning |
| --- | --- |
| `type` | `MEDICAL_HISTORY`, `ALLERGY`, `TREATMENT` or `VET_VISIT`. |
| `severity` | `MILD`, `MODERATE` or `SEVERE`. Required for `ALLERGY`, optional (usually `null`) for the other types. |
| `daysUntilFollowUp` | Whole days from today to `followUpDate`. `null` without a follow-up, negative when it has passed. |
| `followUpDone` | `true` once the follow-up was marked done (see `PATCH .../follow-up-done`). Never `null`: rows from before this field existed read as `false`. Changing `followUpDate` in a PUT resets it to `false`. |
| `attachmentUrl` | Ends in `.pdf` for PDFs; anything else is an image. |

## Endpoints

### `GET /api/health-records?petId=&type=`
Lists the user's records, newest `recordDate` first (ties: newest id first). Both filters are optional:
- `petId`: only that pet's records (404 if the pet is not yours).
- `type`: only records of that type. An unknown type returns `400` `{"message":"Invalid value for 'type'"}`.

Response `200`: `[HealthRecordResponse, ...]`

### `GET /api/health-records/summary?petId=`
The summary card. `petId` is optional; without it the summary covers all of the user's pets (404 if the pet is not yours).

```json
{
  "petId": 3,
  "allergies": [
    { "id": 14, "petId": 3, "petName": "Bruno", "title": "Chicken protein allergy", "severity": "MODERATE" },
    { "id": 15, "petId": 3, "petName": "Bruno", "title": "Flea bite dermatitis", "severity": "MILD" }
  ],
  "countsByType": { "MEDICAL_HISTORY": 1, "ALLERGY": 2, "TREATMENT": 1, "VET_VISIT": 1 },
  "totalRecords": 5,
  "lastVetVisit": "2026-09-15",
  "nextFollowUp": "2027-03-15"
}
```

| Field | Meaning |
| --- | --- |
| `allergies` | Every `ALLERGY` record, most severe first, then by title. |
| `countsByType` | Always has all four types (0 when there are none). |
| `lastVetVisit` | The newest `recordDate` of a `VET_VISIT` record. `null` if there is none. |
| `nextFollowUp` | The earliest `followUpDate` that is today or later and not marked done, across all types. Past and done follow-ups are ignored. `null` if none. |

An empty pet returns `allergies: []`, all counts 0, `totalRecords: 0` and both dates `null`.

### `GET /api/health-records/{id}`
Response `200`: `HealthRecordResponse`. `404` if not found or not yours.

### `POST /api/health-records`
Creates a record. Response `201`: `HealthRecordResponse`.

```json
{
  "petId": 3,
  "type": "ALLERGY",
  "title": "Chicken protein allergy",
  "recordDate": "2025-11-10",
  "details": "Itchy skin and ear infections after chicken-based food.",
  "severity": "MODERATE",
  "vetName": null,
  "clinicName": null,
  "diagnosis": null,
  "treatment": null,
  "medication": null,
  "followUpDate": null,
  "attachmentUrl": null
}
```

Rules (`400` with `message` and `fieldErrors` when broken):

| Field | Rule |
| --- | --- |
| `petId` | Required. Must be one of your pets (otherwise **404**). |
| `type` | Required. One of the four types. |
| `title` | Required, not blank, max 120. |
| `recordDate` | Required. Cannot be in the future. |
| `severity` | Required when `type` is `ALLERGY`. |
| `followUpDate` | Optional. Cannot be before `recordDate` (the same day is fine; a past follow-up is fine). |
| `details` | Optional, max 4000. |
| `vetName` / `clinicName` | Optional, max 100 / 120. |
| `diagnosis` / `treatment` / `medication` | Optional, max 500 / 500 / 300. |
| `attachmentUrl` | Optional, max 600. Use the URL from the attachment upload. |

Blank optional text is stored as `null`. Every optional field is accepted for every type; the form shows the fields that fit the type (allergy: severity; vet visit: vet, clinic, diagnosis, treatment, medication, follow-up) plus any field that already has a value.

Example error:

```json
{ "message": "Please choose how severe the allergy is", "fieldErrors": { "severity": "Please choose how severe the allergy is" } }
```

### `PUT /api/health-records/{id}`
Same body and rules as POST. Response `200`: `HealthRecordResponse`. `404` if the record is not yours, or if `petId` names someone else's pet. Send the existing `attachmentUrl` back to keep the attachment; send `null` to remove it.

### `PATCH /api/health-records/{id}/follow-up-done`
Marks the record's follow-up as done, or not done again ("Undo"). Body:

```json
{ "done": true }
```

Response `200`: the updated `HealthRecordResponse` (with `followUpDone` set).

| Status | When |
| --- | --- |
| `400` `{"message":"This record has no follow-up date to mark as done"}` | The record has no `followUpDate`. |
| `400` `{"message":"done is required","fieldErrors":{"done":"done is required"}}` | `done` is missing or `null`. |
| `404` `{"message":"Health record not found"}` | Not found, or another user's record. |

```
curl -X PATCH -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" -d '{"done":true}' http://localhost:8080/api/health-records/21/follow-up-done
```

On the Health Records page, each record with a follow-up date has a "Mark follow-up done" button (it becomes "Undo"). A done follow-up shows a green "Follow-up done" badge; a past follow-up that is not done shows a red "Overdue follow-up" badge.

### `DELETE /api/health-records/{id}`
Response `204`, no body. `404` if not yours. Deleting a record never deletes the pet. Deleting a **pet** deletes all its health records (database `ON DELETE CASCADE`, see below).

### `POST /api/health-records/attachment`
Multipart upload with one field named `file`. **PDF, JPG or PNG**, max 5 MB.

- JPG/PNG go through the Stage 1 photo storage (`PhotoStorageService`: Cloudinary, or local `/uploads` when Cloudinary is not set), uncropped, exactly like Stage 2 certificates.
- PDFs are saved in the same local upload folder (`UPLOAD_DIR`, default `uploads`) and served from `/uploads/<uuid>.pdf`. The Stage 1 photo storage only accepts images, so PDFs are never sent to Cloudinary. The file must really be a PDF (it must start with `%PDF-`).

```
curl -H "Authorization: Bearer $TOKEN" -F "file=@lab-report.pdf;type=application/pdf" http://localhost:8080/api/health-records/attachment
```

Response `200`: `{ "url": "http://localhost:8080/uploads/3f2c...e1.pdf" }`

Errors: `400` `Only PDF, JPG or PNG files are allowed`, `400` `This file is not a valid PDF`, `413` when the file is over 5 MB (Spring's upload limit answers first with the shared message `Photo is too large (max 5 MB)`).

Put the returned `url` in `attachmentUrl` when you create or update the record. Like pet photos and certificates, uploaded files are public to anyone who has the (random, unguessable) link.

## Database

The table is created by Hibernate (`spring.jpa.hibernate.ddl-auto=update`) from `healthrecords/model/HealthRecord.java`, which is the source of truth. A matching hand-written script is in [sql/health-records-schema.sql](sql/health-records-schema.sql) (documentation and fallback only), and demo data is in [sql/health-records-seed.sql](sql/health-records-seed.sql).

### `health_records`

| Column | Type | Null | Notes |
| --- | --- | --- | --- |
| `id` | `bigint` identity | no | Primary key. |
| `pet_id` | `bigint` | no | FK to `pets(id)`, **ON DELETE CASCADE**. Indexed (`idx_health_records_pet_id`). |
| `type` | `varchar(20)` | no | `CHECK` in `MEDICAL_HISTORY`, `ALLERGY`, `TREATMENT`, `VET_VISIT`. |
| `title` | `varchar(120)` | no | |
| `record_date` | `date` | no | Indexed (`idx_health_records_record_date`). |
| `details` | `text` | yes | The API limits it to 4000 characters. |
| `severity` | `varchar(10)` | yes | `CHECK` in `MILD`, `MODERATE`, `SEVERE`. |
| `vet_name` | `varchar(100)` | yes | |
| `clinic_name` | `varchar(120)` | yes | |
| `diagnosis` | `varchar(500)` | yes | |
| `treatment` | `varchar(500)` | yes | |
| `medication` | `varchar(300)` | yes | |
| `follow_up_date` | `date` | yes | |
| `follow_up_done` | `boolean` | yes | Added by `ddl-auto=update` on the next backend start. `NULL` (existing rows) means not done. |
| `attachment_url` | `varchar(600)` | yes | |
| `created_at` | `timestamptz` | no | Set on insert. |
| `updated_at` | `timestamptz` | no | Set on insert and on every update. |

"Not in the future", "follow-up not before the record date" and "an allergy has a severity" are checked by the API, not by the database.

### Relationships

```
users (1) ──< pets (owner_id) (1) ──< health_records (pet_id, ON DELETE CASCADE)
```

- A health record belongs to exactly one pet; a pet belongs to exactly one user. Records have no user column: ownership always goes through `health_records.pet_id -> pets.owner_id -> users.id`, and every query joins on it.
- Deleting a pet (`DELETE /api/pets/{id}`) makes PostgreSQL delete that pet's health records, the same way it deletes its vaccinations. `Pet.java` was not changed for this.
- Deleting a health record deletes only that row; the pet stays.

### Running the scripts (psql)

```
\c pettis
\i 'D:/pettis/docs/sql/health-records-schema.sql'   -- only if the backend has not created the table yet
\i 'D:/pettis/docs/sql/health-records-seed.sql'     -- needs the demo users and pets from seed-demo-data.ps1
```

Check the result:

```sql
SELECT h.id, u.full_name AS owner, u.email, p.name AS pet, h.type, h.title, h.severity,
       h.record_date, h.follow_up_date
FROM health_records h
JOIN pets p ON p.id = h.pet_id
JOIN users u ON u.id = p.owner_id
ORDER BY u.email, p.name, h.record_date DESC;

SELECT type, COUNT(*) AS records
FROM health_records
GROUP BY type
ORDER BY type;
```
