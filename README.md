# Campus Equipment Lending API

Spring Boot REST API for managing campus lending desks, physical equipment listings, category & date-availability catalog search, JWT authentication, loan requests, atomic reservation approval, handover tracking (pickup/return), in-app notifications, and equipment image uploads.

Built to satisfy **both**:
- **Lab 02 exact contract**: package `edu.sst.campusequipmentlending`, entry point `CampusEquipmentLendingApplication`, `LendingDeskProfile` & `EquipmentItem` modules with exact entity, DTO, repository, service, and controller method names and routes.
- **Final Project Brief**: `Category`, `UserAccount` (JWT auth & RBAC), `LoanRequest` lifecycle with pessimistic locking against concurrent double-booking, `Notification` system, equipment image upload, global error handler, integration tests, Docker + PostgreSQL Compose, OpenAPI/Swagger, Postman collection, and GitHub Actions CI.

---

## Architecture & Workflow

### Core Modules
| Module | Controller | Base Route | Role Access |
|---|---|---|---|
| Auth | `AuthController` | `/api/auth` | `register`/`login` public; `me` authenticated |
| Lending Desk Profiles *(Lab 02)* | `LendingDeskProfileController` | `/api/profiles` | Read/search: authenticated; Write: `STAFF` |
| Equipment Items *(Lab 02)* | `EquipmentItemController` | `/api/listings` | Read/search/image GET: authenticated; Write/retire/image POST: `STAFF` |
| Categories | `CategoryController` | `/api/categories` | Read: authenticated; Write: `STAFF` |
| Loan Requests | `LoanRequestController` | `/api/loans` | Create/cancel own: `STUDENT`; Approve/decline/pickup/return: `STAFF`; Read: own for `STUDENT`, all for `STAFF` |
| Notifications | `NotificationController` | `/api/notifications` | Own notifications only |

### Loan Status State Machine
```text
PENDING     ──► APPROVED | DECLINED | CANCELLED
APPROVED    ──► CHECKED_OUT | CANCELLED
CHECKED_OUT ──► RETURNED
```
- **Inclusive date ranges**: `[startDate, endDate]` includes both boundary dates. Requests where `endDate < startDate` return `400 Bad Request`.
- **Pending requests do not reserve inventory**.
- **Atomic approval**: `LoanRequestService.approve` executes inside `@Transactional(isolation = Isolation.READ_COMMITTED)` and acquires a **`PESSIMISTIC_WRITE` row lock (`SELECT ... FOR UPDATE`) on the parent `EquipmentItem` row** before checking for overlapping `APPROVED` or `CHECKED_OUT` loans. When two staff members simultaneously attempt to approve overlapping requests for the same camera, exactly one succeeds (`200 OK`) and the other receives `409 Conflict`.
- **Physical return check on pickup**: `recordPickup` also locks the parent `EquipmentItem` row and rejects pickup with `409 Conflict` if another loan for the same unit is still `CHECKED_OUT`.
- **Retired equipment**: remains visible in historical loans and cannot accept new requests (`409 Conflict`).

---

## Tech Stack
- Java 17, Spring Boot 3.4.4, Spring Web, Spring Data JPA, Spring Security (JWT via JJWT 0.12.6), Bean Validation, Actuator
- Springdoc OpenAPI / Swagger UI (`/swagger-ui.html`, `/v3/api-docs`)
- PostgreSQL 16 (Docker Compose / `postgres` profile) & H2 file-backed DB (zero-setup local default)
- Maven Wrapper (`./mvnw`)
- JUnit 5, Spring Boot Test, MockMvc
- Docker & Docker Compose, GitHub Actions CI

---

## Getting Started

### Option A: Run Locally (Zero Setup — Persistent H2 File DB)
Data persists across restarts in `./data/campus_lending.mv.db`.

```bash
./mvnw spring-boot:run
```

- API Base URL: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- H2 Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:file:./data/campus_lending;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE`, User: `sa`, Password: empty)
- Health Check: `http://localhost:8080/actuator/health`

### Option B: Run with PostgreSQL via Docker Compose
```bash
docker compose up --build
```
This starts:
- `postgres:16-alpine` on port `5432` with a persistent volume (`postgres_data`)
- `campus-lending-api` on port `8080` with `SPRING_PROFILES_ACTIVE=postgres` and persistent uploads volume (`uploads_data`)

### Environment Variables
| Variable | Default (Local) | Description |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | *(default H2 file)* | Set to `postgres` for PostgreSQL |
| `DB_URL` | `jdbc:h2:file:./data/...` | JDBC connection URL |
| `DB_USERNAME` | `sa` | Database username |
| `DB_PASSWORD` | *(empty)* | Database password |
| `JWT_SECRET` | dev-only default | **Override in production** (>= 32 bytes) |
| `JWT_EXPIRATION_MINUTES` | `120` | Token lifetime in minutes |
| `UPLOAD_DIR` | `./uploads` | Directory for uploaded PNG/JPEG equipment images |
| `SEED_ENABLED` | `true` | Toggle idempotent startup sample data |

---

## Seeded Sample Data & Demo Accounts
When `SEED_ENABLED=true` (default in local & Docker runs; disabled in `test` profile), `DataInitializer` idempotently seeds:

### Accounts
| Role | Name | Email | Password |
|---|---|---|---|
| `STAFF` | Maya Patel | `staff1@campus.test` | `StaffPass123!` |
| `STAFF` | Devon Brooks | `staff2@campus.test` | `StaffPass123!` |
| `STUDENT` | Alice Nguyen | `alice@campus.test` | `StudentPass123!` |
| `STUDENT` | Bob Hernandez | `bob@campus.test` | `StudentPass123!` |

### Sample Records (includes Lab 02 sample walkthrough)
- **Profile**: `Media Lab Lending Desk` (`media-desk@example.test`), summary `"Camera and audio equipment"`, tags `["media"]`
- **Profile**: `Maker Studio Desk` (`maker-desk@example.test`), summary `"Hardware, soldering, and electronics toolkits"`, tags `["hardware", "toolkit"]`
- **Categories**: `Cameras`, `Microphones`, `Toolkits`
- **Listings**:
  - `Camera CAM-014` (`CAM-014`) — `"Mirrorless camera kit with battery and bag"`, tag `camera`, owner `Media Lab Lending Desk`
  - `Shotgun Mic MIC-007` (`MIC-007`) — owner `Media Lab Lending Desk`
  - `Electronics Toolkit TK-003` (`TK-003`) — owner `Maker Studio Desk`
  - `Retired DSLR CAM-001` (`CAM-001`, `retired: true`) — kept for historical records only

---

## DTO Design & PATCH / Explicit `null` Semantics

All controllers accept dedicated request DTOs (`CreateRequest`, `ReplaceRequest`, `PatchRequest`) and return `Response` DTOs. JPA entities stay strictly inside the persistence and service layers.

- **`POST` (`CreateRequest`)**: Required fields validated via Jakarta Bean Validation. Generated IDs are assigned by the database.
- **`PUT` (`ReplaceRequest`)**: Replaces the full editable state while preserving the record's generated ID and audit timestamps.
- **`PATCH` (`PatchRequest`)**: All fields are nullable wrapper types (`String`, `Long`, `Set<String>`, `Boolean`).
  - **Explicit `null` handling**: A field set to `null` (whether omitted in JSON or explicitly sent as `"deskName": null`) is **ignored**, preserving the existing persisted value.
  - Passing an empty or whitespace-only string (e.g. `"deskName": "   "`) fails validation with **`400 Bad Request`**.
  - Providing a `tags` array replaces the normalized (trimmed, lowercased, deduplicated) tag set.

### Tags & Contact Emails
- Contact emails are trimmed, lowercased, and enforced unique case-insensitively (`409 Conflict` on duplicate).
- Tags are normalized to trimmed lowercase unique values.
- Tag search (`GET /api/profiles/search?tag=...`, `GET /api/listings/search?tag=...`) uses bound JPQL parameters with `LOWER(t) = LOWER(:tag)` and `DISTINCT` so each matching record is returned once regardless of query casing. Blank `tag` returns `400 Bad Request`; no match returns `[]`.

---

## API Reference & Quick Examples

Import [`postman/Campus-Equipment-Lending.postman_collection.json`](postman/Campus-Equipment-Lending.postman_collection.json) into Postman for the full interactive request checklist.

### 1. Authenticate (obtain JWT)
```bash
curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"staff1@campus.test","password":"StaffPass123!"}'
```

### 2. Lab 02 Endpoints
| Method | Path | Method Name | Description |
|---|---|---|---|
| `POST` | `/api/profiles` | `create` | Create desk profile (`201`, `STAFF`) |
| `GET` | `/api/profiles` | `findAll` | List all desk profiles (`200`) |
| `GET` | `/api/profiles/{id}` | `findById` | Get desk profile by ID (`200`/`404`) |
| `PUT` | `/api/profiles/{id}` | `replace` | Replace full editable state (`200`, `STAFF`) |
| `PATCH` | `/api/profiles/{id}` | `patch` | Partial update (`200`, `STAFF`) |
| `GET` | `/api/profiles/search?tag=...` | `searchByTag` | Exact case-insensitive tag search (`200`) |
| `POST` | `/api/listings` | `create` | Create equipment listing (`201`, `STAFF`) |
| `GET` | `/api/listings` | `findAll` | List or filter catalog (`categoryId`, `tag`, `q`, `startDate`, `endDate`, `includeRetired`) |
| `GET` | `/api/listings/{id}` | `findById` | Get listing by ID (`200`/`404`) |
| `PUT` | `/api/listings/{id}` | `replace` | Replace full editable state (`200`, `STAFF`) |
| `PATCH` | `/api/listings/{id}` | `patch` | Partial update (`200`, `STAFF`) |
| `GET` | `/api/listings/search?tag=...` | `searchByTag` | Exact case-insensitive tag search (`200`) |
| `GET` | `/api/listings/by-owner/{ownerId}` | `findByOwnerId` | Listings for owner desk (`404` if owner missing) |

### 3. Additional Final Project Endpoints
| Method | Path | Role | Description |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Register a new `STUDENT` account (`201`) |
| `POST` | `/api/auth/login` | Public | Authenticate and receive JWT (`200`) |
| `GET` | `/api/auth/me` | Any | Get authenticated user info (`200`) |
| `POST` / `GET` / `PUT` | `/api/categories[/{id}]` | Write: `STAFF` | Manage equipment categories |
| `POST` | `/api/listings/{id}/retire` | `STAFF` | Retire equipment (blocks future loans) |
| `POST` | `/api/listings/{id}/image` | `STAFF` | Upload PNG/JPEG image (max 5 MB, magic-byte validated) |
| `GET` | `/api/listings/{id}/image` | Any | Stream uploaded equipment image |
| `POST` | `/api/loans` | `STUDENT` | Submit `PENDING` loan request (`201`) |
| `GET` | `/api/loans[?status=...]` | Any | Own loans (`STUDENT`) or all loans (`STAFF`) |
| `GET` | `/api/loans/{id}` | Owner or `STAFF` | Read single loan (`403` for other students) |
| `POST` | `/api/loans/{id}/approve` | `STAFF` | Atomic overlap check + approve + notify |
| `POST` | `/api/loans/{id}/decline` | `STAFF` | Decline pending request + notify |
| `POST` | `/api/loans/{id}/cancel` | Owner `STUDENT` | Cancel own `PENDING` or `APPROVED` loan |
| `POST` | `/api/loans/{id}/pickup` | `STAFF` | Record pickup (`409` if still checked out) |
| `POST` | `/api/loans/{id}/return` | `STAFF` | Record physical return |
| `GET` | `/api/notifications` | Any | Current user's notifications |
| `PATCH` | `/api/notifications/{id}/read` | Owner | Mark notification as read |

### HTTP Status Codes
- `200 OK`: Successful reads and updates
- `201 Created`: Resource created
- `400 Bad Request`: Validation error, blank tag, invalid date range, malformed JSON, invalid image file
- `401 Unauthorized`: Missing/invalid credentials or JWT
- `403 Forbidden`: Insufficient role or accessing another student's loan
- `404 Not Found`: Missing profile, listing, owner, category, loan, notification, or image
- `409 Conflict`: Duplicate email/asset tag/category, overlapping loan approval, invalid state transition, retired item request, or unreturned pickup
- `413 Payload Too Large`: Uploaded file exceeds 5 MB

---

## Running Tests & Verification

```bash
./mvnw -B verify
```

### Integration Test Suites
1. **`CampusEquipmentLendingLab02IntegrationTest`**: Full Lab 02 CRUD, duplicate email (`409`), mixed-case distinct tag search, empty search results (`[]`), owner lookup & unknown owner (`404`), `PUT` full replace, `PATCH` partial update with explicit `null` preservation, blank field rejection (`400`), missing record (`404`), invalid email (`400`).
2. **`LoanWorkflowAndSecurityIntegrationTest`**: JWT `401` rejection, student-only self-registration, `403` RBAC enforcement, inclusive date validation (`400`), pending non-reserving availability, approval notification + mark-as-read, cross-student isolation (`403` on read/cancel), pickup/return lifecycle, cancel-after-pickup rejection (`409`), pickup-before-previous-return rejection (`409`), retired item rejection (`409`), PNG magic-byte image upload validation.
3. **`ConcurrentLoanApprovalIntegrationTest`**: Fires two simultaneous `POST /api/loans/{id}/approve` requests for overlapping loans on the same camera from two staff threads synchronized via `CountDownLatch`, asserting **exactly one `200 OK`** and **exactly one `409 Conflict`**, and verifying the losing student receives `403 Forbidden` when trying to read or cancel the winning loan.

### CI Pipeline
GitHub Actions workflow [`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs `./mvnw -B verify` on JDK 17 and builds the Docker image on every push/PR to `main` or `master`.
