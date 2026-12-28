# Exam reference: Junaid's features

Features: Smart Pet ID and QR, Adoption, Vets and Consultations, Patient communication (chat), Lost and Found, Pet Face Match.

**Search in VS Code (Ctrl+Shift+F):**

- `FLOW:` shows how a file connects to the next one
- `MODIFY:` shows where to change something, with code to copy

Short paths used below:

- `BE/` = `backend/src/main/java/com/pettis/`
- `FE/` = `frontend/src/features/`

---

## 1. Which file do I open?

| The examiner asks for | Open |
|---|---|
| New button, text, colour, layout | the page or component in `FE/<feature>/components/` |
| What a button does | the function used in its `onClick`, in the same file |
| New input in a form | the form component, then DTO, service and entity (section 2) |
| New endpoint or URL | `controller/` |
| A rule or calculation, limits, who may do it | `service/` |
| Fields sent or returned as JSON | `dto/` |
| New search or count in the database | `repository/` |
| New column | `model/` (the entity) |
| Validation, Pet and Lost and Found | annotations in the DTO (`@NotBlank`, `@Size`, `@Min`) |
| Validation, Adoption and Vets | `problems.put("field", "message")` in the service |
| Green message after saving | `frontend/src/lib/toast.js` (shared) |
| Labels of statuses and species | `frontend/src/lib/careFormat.js` (shared), `FE/lostfound/utils/lostFoundFormat.js` |

All features use the same path:

```
Page (React) -> api('/api/...') -> Controller -> Service -> Repository -> Entity = table row
Page shows it <- JSON            <- response DTO <- toResponse / toView <-
```

`frontend/src/app/.../page.js` only loads the page from `FE/`. Do not edit it.

---

## 2. Add a new field, step by step

Example: `color` for a pet. The same order works for every feature.

| Step | File | Code |
|---|---|---|
| 1 | `BE/petid/model/Pet.java` | `@Column(length = 40) private String color;` |
| 2 | `BE/petid/dto/PetDtos.java`, `PetRequest` (last) | `, @Size(max = 40) String color` |
| 3 | same file, `PetResponse` (last) | `, String color` |
| 4 | `BE/petid/service/PetService.java`, `apply` | `pet.setColor(blankToNull(req.color()));` |
| 5 | same file, `toResponse` (last value) | `, p.getColor()` |
| 6 | `BE/demo/DemoDataSeeder.java`, `BE/demo/DemoActivitySeeder.java` | add `, null` to `new PetRequest(...)` |
| 7 | `FE/petid/components/PetForm.js`, `useState` | `color: initial?.color \|\| '',` |
| 8 | same file, the form | a `<Field>` with an `<input>` |
| 9 | `FE/petid/components/PetCard.js` | `<Fact label="Colour">{pet.color}</Fact>` |
| 10 | terminal | restart the backend |

The same steps in the other features:

| | Adoption | Vet profile | Consultation | Lost and Found |
|---|---|---|---|---|
| Example | `color` | `clinicAddress` | `urgent` | `reward` |
| Entity | `AdoptionListing` | `VetProfile` | `Consultation` | `PetReport` |
| Request DTO | `ListingRequest` | `VetProfileRequest` | `CreateConsultationRequest` | `PetReportRequest` |
| Response DTO | `ListingView` | `VetProfileView`, `VetPublicProfile` | `ConsultationView` | `PetReportResponse` |
| Save it in | `applyFields` | `update` | `create` | `apply` |
| Return it in | `toView` | `toOwnView`, `publicProfile` | `toView` | `toResponse` |
| Form | `AdoptionForm.js` | `VetProfilePage.js` | `VetDetailPage.js` | `PetReportForm.js` |
| Shown in | `AdoptionDetailPage.js` | `VetDetailPage.js` | `ConsultationDetailPage.js` | `ReportDetailPage.js` |
| Also change | - | - | - | 3 calls in the tests (section 3) |

---

## 3. When something goes wrong

| What you see | Reason and fix |
|---|---|
| About 100 errors "cannot find symbol getName()" | One small mistake stops Lombok. Find the one error that is **not** about a getter or setter and fix it first. |
| "constructor ... cannot be applied to given types" | A DTO is a record: values must match in number and order. Fix the `new XxxResponse(...)` or `new XxxRequest(...)`. |
| Backend does not start after changing `PetReportRequest` | Tests are compiled too. Add `null` in `LostFoundUnitTests` (2 places) and `LostFoundScanLinkUnitTests` (1 place), or run `mvn spring-boot:run "-Dmaven.test.skip=true"`. |
| The value is not saved, but there is no error | The name in the frontend body is different from the DTO, or the setter is missing in the service. Unknown JSON names are ignored. |
| The value is saved but not shown | It is missing in the response DTO or in `toResponse` / `toView`. |
| New endpoint gives 401 or 403 | Everything except `/api/public/**` needs a login. |
| New endpoint gives 404 or 405 | The backend was not restarted, or the method (GET, POST, PATCH) or address is different. |
| New column is not created | Do not use `nullable = false`: old rows have no value for it. |
| Saving a new enum value gives a database error | Hibernate made a check rule with the old values. Run the `alter table ... drop constraint` line that is written in the enum file. |
| "cannot find symbol class List / LocalDate" | Missing import. In VS Code: Ctrl+. on the red word. |

There are no migration files. Hibernate adds new columns at startup (`ddl-auto=update` in `application.properties`).

---

## 4. Smart Pet ID and QR

| | Files |
|---|---|
| Frontend | `FE/petid/components/`: `DashboardPage.js`, `PetCard.js`, `PetForm.js`, `NewPetPage.js`, `EditPetPage.js`, `ScanAlertsPanel.js`, `PublicPetPage.js` |
| QR picture | `frontend/src/components/ui/QrCode.js` (on screen), `frontend/src/lib/qrCode.js` (download) |
| Controllers | `PetController` `/api/pets`, `PublicPetController` `/api/public/pets`, `AlertController` `/api/alerts`, `/api/dashboard/summary` |
| Services | `PetService`, `ScanService`, `QrCodeService` |
| DTO | `PetDtos`, `AlertDtos` |
| Repository and entity | `PetRepository` / `Pet` (table `pets`), `ScanAlertRepository` / `ScanAlert` (table `scan_alerts`) |

**Save a pet:** `PetForm.handleSubmit` -> POST or PUT `/api/pets` -> `PetController` -> `PetRequest` (`@Valid`) -> `PetService.create` or `update` -> `apply` -> `PetRepository.save` -> `pets` -> `toResponse` -> dashboard.

**Scan a QR:** phone opens `/pet/{tagCode}` -> `PublicPetPage.js` -> GET the pet, then POST `/scan` -> `ScanService` -> saves `ScanAlert`, notifies the owner -> dashboard loads it (every 10 seconds).

**Good to know:** the QR contains only the address of the public page, not the pet's data. So the pet can change without a new QR. The website draws the QR in the browser. The backend endpoint `/qr` makes a PNG too, but the website does not use it.

| Possible question | Where |
|---|---|
| Add a field to the pet | section 2 |
| Show one more fact to the finder | `facts` in `PublicPetPage.js` and `PublicPetResponse` |
| Change the QR colour or the text below it | `QrCode.js`, `lib/qrCode.js` |
| New button on the pet card | `PetCard.js` (example: Copy link) |
| Change the alert text | `ScanService`, step 3 |
| List pets by species | `PetController`, `PetService`, `PetRepository` (example `listBySpecies`) |
| New number on the dashboard | `ScanService.summary`, `DashboardSummary`, `StatCard` in `DashboardPage.js` |

---

## 5. Adoption

| | Files |
|---|---|
| Frontend | `FE/adoption/components/`: `AdoptionPage.js` (list), `AdoptionDetailPage.js` (one listing, requests), `AdoptionForm.js`, `NewAdoptionPage.js`, `EditAdoptionPage.js`, `MyAdoptionPage.js` |
| Controller | `AdoptionController` `/api/adoption` |
| Service | `AdoptionService` |
| DTO | `AdoptionDtos` |
| Repository and entity | `AdoptionListingRepository` / `AdoptionListing` (`adoption_listings`), `AdoptionRequestRepository` / `AdoptionRequest` (`adoption_requests`) |

**Create a listing:** `AdoptionForm.submit` -> `NewAdoptionPage` POST `/api/adoption/listings` -> `AdoptionController` -> `ListingRequest` -> `AdoptionService.create` -> `applyFields` (checks and copies) -> save -> `toView` -> listing page.

**Adopt:** "Send request" -> POST `/listings/{id}/requests` -> `sendRequest` -> `adoption_requests` -> poster is notified -> "Accept" -> PATCH `/requests/{id}/accept` -> request ACCEPTED, listing ADOPTED, other waiting requests DECLINED.

| Possible question | Where |
|---|---|
| Add a field to the listing | section 2. `AdoptionForm.js` has 4 places, numbered in the comments |
| New filter | `EMPTY_FILTERS` and an input in `AdoptionPage.js`, `@RequestParam` in `browse`, one `where.and(...)` in the service |
| Change the order of the list | `Sort` in `AdoptionService.browse` |
| Change a limit | `MAX_ACTIVE_LISTINGS` and the constants next to it in `AdoptionService` |
| New validation | `applyFields` (backend), `validate` in `AdoptionForm.js` |
| Count the requests of a listing | example `requestCount` in the controller and service |
| New button for the poster | `AdoptionDetailPage.js` |

---

## 6. Vets and Consultations

| | Files |
|---|---|
| Frontend | `FE/televet/components/`: `VetsPage.js`, `VetDetailPage.js` (profile and "Ask this vet"), `VetProfilePage.js`, `VetDashboardPage.js`, `ConsultationsPage.js`, `ConsultationDetailPage.js`, `VetActionsPanel.js` |
| Controllers | `VetController` `/api/vets`, `/api/vet/profile`; `ConsultationController` `/api/consultations` |
| Services | `VetProfileService`, `ConsultationService` |
| DTO | `VetDtos`, `ConsultationDtos` |
| Repository and entity | `VetProfileRepository` / `VetProfile` (`vet_profiles`), `ConsultationRepository` / `Consultation` (`consultations`), `ConsultationRatingRepository` / `ConsultationRating` (`consultation_ratings`) |

**Ask a vet:** `VetDetailPage.submit` -> POST `/api/consultations` -> `ConsultationController` -> `CreateConsultationRequest` -> `ConsultationService.create` -> checks -> save as REQUESTED -> vet is notified -> `toView` -> consultation page.

**Status:** REQUESTED -> ACCEPTED or DECLINED (vet). ACCEPTED -> COMPLETED (vet). The owner can cancel while it is REQUESTED or ACCEPTED, and rate it when COMPLETED.

| Possible question | Where |
|---|---|
| New field in the vet profile | section 2 |
| New action or status button | `ConsultationController`, `ConsultationService`, `ConsultationDetailPage.js` (example `reopen`) |
| New filter for vets | `VetsPage.js`, `VetController.directory`, `VetProfileService.directory` |
| Change the order of vets | `sortedByRating` in `VetProfileService` |
| Longest or shortest question | `create` in `ConsultationService` and the check in `VetDetailPage.js`. Over 1000 letters the column must grow too, as in section 7 |
| How many open questions per vet | `MAX_OPEN_PER_VET` in `ConsultationService` |

---

## 7. Patient communication (chat)

| | Files |
|---|---|
| Frontend | `FE/televet/components/ConsultationChat.js`, inside `ConsultationDetailPage.js` |
| Controller | `ConsultationController`: `/messages`, `/photo`, `/read` |
| Service | `ConsultationService`: `messages`, `send` |
| DTO | `SendMessageRequest`, `MessageView` in `ConsultationDtos` |
| Repository and entity | `ConsultationMessageRepository` / `ConsultationMessage` (`consultation_messages`) |

**Send:** text box -> `send()` -> POST `/api/consultations/{id}/messages` -> `ConsultationService.send` (who, status, length) -> save -> notify the other person -> `toMessage` -> added to the list.

**Receive:** every 5 seconds GET `/messages?afterId=<last id>` returns only newer messages. This is polling, not a WebSocket.

| Possible question | Where |
|---|---|
| Ready-made answer button | `ConsultationChat.js` (example "Say thank you") |
| Longer messages | 3 places: `MAX_LEN` in `ConsultationChat.js`, `send` in the service, `@Column(length)` in `ConsultationMessage` |
| Faster updates | `POLL_MS` in `ConsultationChat.js` |

For longer messages Hibernate does not enlarge the existing column. Run this once in the database: `alter table consultation_messages alter column body type varchar(2000);`

---

## 8. Lost and Found

| | Files |
|---|---|
| Frontend | `FE/lostfound/components/`: `LostFoundPage.js` (list), `PetReportForm.js`, `NewReportPage.js`, `EditReportPage.js`, `ReportDetailPage.js`, `PetReportCard.js`, `LostFoundActivityTab.js`, `LostFoundResolveDialog.js`, `CompareReportsPage.js`, `WeatherAdviceCard.js` |
| On the QR page | `FinderActions.js`, `LostFoundSightingSheet.js`, `FE/lostfound/hooks/useFinder.js` |
| Controllers | `PetReportController` and `LostFoundScanLinkController` `/api/lost-found`, `LostFoundPublicController` `/api/public/lost-found` |
| Services | `PetReportService`, `LostFoundScanLinkService`, `LostFoundFollowUpScheduler` (daily reminder), `external/LostFoundWeatherService` (Open-Meteo) |
| DTO | `PetReportDtos`, `PetSightingDtos` |
| Repository and entity | `PetReportRepository` / `PetReport` (`pet_reports`), `PetSightingRepository` / `PetSighting` (`pet_sightings`) |

**Create a report:** `PetReportForm.handleSubmit` -> POST `/api/lost-found/reports` -> `PetReportController` -> `PetReportRequest` (`@Valid`) -> `PetReportService.create` -> `validate`, `apply` -> save -> people with similar reports are notified -> `toResponse` -> report page.

**A finder helps:** scan QR -> `useFinder.js` asks if the pet is missing -> "I found this pet" -> POST `/by-tag/{tagCode}/sighting` -> `submitSighting` -> `pet_sightings` -> owner is notified and reads it in the Activity tab.

| Possible question | Where |
|---|---|
| Add a field to the report | section 2. `PetReportForm.js` has 4 places, numbered in the comments |
| New filter | `params` in `LostFoundPage.js`, `@RequestParam` and `SearchFilters`, one `p.add(...)` in `PetReportService` |
| Change the match score | `W_COLOR` and the other weights in `PetReportService` (they add up to 100) |
| New validation | annotation in `PetReportRequest`; rules with two fields in `PetReportService.validate` |
| New button on a report | `ReportDetailPage.js` (example "Print poster") |
| Only my open reports | example `myOpen` in the controller, service and repository |
| Change the reminder time | `lostfound.followup.cron` and `lostfound.followup.days` in `application.properties` |

---

## 9. Pet Face Match (part of Lost and Found)

| | Files |
|---|---|
| Frontend | `FE/lostfound/components/`: `PhotoMatchPage.js`, `MyPhotoMatchesPage.js`, `PhotoMatchParts.js` |
| Backend, all in `BE/lostfound/match/` | `MatchController` `/api/lost-found/match`, `PetMatchService`, `TraitService` and `GeminiVisionClient` (read the photo), `MatchScoringService` (score) |
| DTO, entities | `PetMatchDtos`, `PetMatchCandidate` (`pet_match_candidates`), `PetTraitProfile` (`pet_trait_profiles`) |

**Flow:** photo -> POST `/api/lost-found/match` -> `PetMatchService.match` -> Gemini returns species, colours, pattern -> `MatchScoringService` compares them with the open lost reports -> best 5 -> "Notify the owner" -> owner confirms -> a direct chat opens.

Gemini only describes the photo. The score is calculated in our own Java code.

| Possible question | Where |
|---|---|
| Show more matches | `MAX_RESULTS` in `PetMatchService` |
| Accept weaker matches | `CUTOFF` in `MatchScoringService` |

---

## 10. Code to copy

**Button and its function** (inside the component)

```jsx
const [count, setCount] = useState(null);

async function loadCount() {
  try {
    setCount(await api(`/api/adoption/listings/${id}/request-count`));
  } catch (e) {
    setError(e.message);   // use the error state of that page
  }
}

<button type="button" className="btn-outline" onClick={loadCount}>Count requests</button>
{count !== null && <p>{count} requests</p>}
```

**Requests from the frontend** (`import { api } from '@/lib/api';`)

```js
await api('/api/pets');                                   // read
await api('/api/pets', { method: 'POST', body: form });   // create
await api(`/api/pets/${id}`, { method: 'PUT', body: form });   // update
await api(`/api/pets/${id}`, { method: 'DELETE' });       // delete
```

**The same four in the controller**

```java
@GetMapping                                    // read
@PostMapping                                   // create
@PutMapping("/{id}")                           // update
@DeleteMapping("/{id}")                        // delete
```

**New endpoint, three layers**

```java
// Controller
@GetMapping("/by-species")
public List<PetResponse> bySpecies(@AuthenticationPrincipal User user, @RequestParam String species) {
    return pets.listBySpecies(user, species);
}

// Service
@Transactional(readOnly = true)
public List<PetResponse> listBySpecies(User owner, String species) {
    return pets.findByOwnerAndSpeciesIgnoreCase(owner, species).stream().map(this::toResponse).toList();
}

// Repository
List<Pet> findByOwnerAndSpeciesIgnoreCase(User owner, String species);
```

**Errors in the service**

```java
throw ApiException.badRequest("Message for the user");   // 400
throw ApiException.notFound("Pet not found");            // 404
```

**Repository names:** `findBy`, `countBy`, `existsBy` + field names + `And`, `IgnoreCase`, `OrderByCreatedAtDesc`. The names must be the field names of the entity.

---

## 11. Shared files: be careful

These are used by other features too: `lib/api.js`, `lib/toast.js`, `lib/careFormat.js`, `components/ui/`, `BE/auth`, `BE/common`, `BE/notifications`. Add to them if you must, but do not change what is there.
