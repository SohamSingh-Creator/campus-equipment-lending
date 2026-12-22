# Campus Equipment Lending (Spring Boot — Lab 02)

Spring Boot REST API for managing campus lending desks (`LendingDeskProfile`) and individual equipment units (`EquipmentItem`) with JPA persistence, DTO-based APIs, and case-insensitive tag search.

---

## Architecture & Modules

- **Base Package**: `edu.sst.campusequipmentlending`
- **Entry Point**: `CampusEquipmentLendingApplication`
- **Database**: Persistent H2 file database (`./data/campus_lending.mv.db`, PostgreSQL mode) by default, with an optional `postgres` Spring profile (`application-postgres.yml`).

### Modules
1. **`LendingDeskProfile`** (`/api/profiles`)
   - Stores `id` (generated), `deskName`, `email` (unique, case-insensitive), `equipmentSummary`, `tags`, `createdAt`, `updatedAt`.
   - Repository: `LendingDeskProfileRepository` (`findByEmailIgnoreCase`, `findDistinctByTag`).
2. **`EquipmentItem`** (`/api/listings`)
   - Stores `id` (generated), `assetName`, `description`, `tags`, `owner` (`@ManyToOne` to `LendingDeskProfile`), `createdAt`, `updatedAt`.
   - Repository: `EquipmentItemRepository` (`findDistinctByTag`, `findByOwner_Id`).

---

## Setup & Database Instructions

### Run Locally (Zero Setup — Persistent H2 File DB)
Data survives application restarts in `./data/campus_lending.mv.db`.

```bash
./mvnw spring-boot:run
```

- API Base URL: `http://localhost:8080`
- H2 Console: `http://localhost:8080/h2-console`
  - JDBC URL: `jdbc:h2:file:./data/campus_lending;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE`
  - User: `sa` | Password: *(empty)*

### Run with PostgreSQL (Optional)
```bash
SPRING_PROFILES_ACTIVE=postgres \
DB_URL=jdbc:postgresql://localhost:5432/campus_lending \
DB_USERNAME=campus_user \
DB_PASSWORD=campus_pass \
./mvnw spring-boot:run
```

---

## DTO Decisions & Update Rules

All controllers accept request DTOs and return response DTOs; JPA entities stay strictly inside the persistence and service layers.

- **`CreateRequest`**: Validates required fields (`deskName`, `email` on profiles; `assetName`, `ownerId` on listings).
- **`ReplaceRequest` (`PUT`)**: Replaces the full editable state while preserving the generated `id` and `createdAt`.
- **`PatchRequest` (`PATCH`)**: Partially updates only supplied fields.
  - **Explicit `null` handling**: Any field set to `null` (whether omitted or explicitly passed as `"field": null` in JSON) is **ignored**, preserving the existing persisted value.
  - Passing a blank string (e.g. `"deskName": "   "`) returns **`400 Bad Request`**.
- **Tags & Emails**:
  - Contact emails are trimmed, lowercased, and enforced unique (`409 Conflict` on duplicate).
  - Tags are normalized to trimmed lowercase unique values; tag search uses bound JPQL parameters with `LOWER(t) = LOWER(:tag)` and `DISTINCT`.

---

## Endpoints & Examples

Import [`postman/Campus-Equipment-Lending.postman_collection.json`](postman/Campus-Equipment-Lending.postman_collection.json) into Postman for the full request checklist.

### `LendingDeskProfileController` (`/api/profiles`)
| HTTP | Path | Java Method | Status Codes |
|---|---|---|---|
| `POST` | `/api/profiles` | `create` | `201`, `400`, `409` |
| `GET` | `/api/profiles` | `findAll` | `200` |
| `GET` | `/api/profiles/{id}` | `findById` | `200`, `404` |
| `PUT` | `/api/profiles/{id}` | `replace` | `200`, `400`, `404`, `409` |
| `PATCH` | `/api/profiles/{id}` | `patch` | `200`, `400`, `404`, `409` |
| `GET` | `/api/profiles/search?tag=...` | `searchByTag` | `200`, `400` |

### `EquipmentItemController` (`/api/listings`)
| HTTP | Path | Java Method | Status Codes |
|---|---|---|---|
| `POST` | `/api/listings` | `create` | `201`, `400`, `404` |
| `GET` | `/api/listings` | `findAll` | `200` |
| `GET` | `/api/listings/{id}` | `findById` | `200`, `404` |
| `PUT` | `/api/listings/{id}` | `replace` | `200`, `400`, `404` |
| `PATCH` | `/api/listings/{id}` | `patch` | `200`, `400`, `404` |
| `GET` | `/api/listings/search?tag=...` | `searchByTag` | `200`, `400` |
| `GET` | `/api/listings/by-owner/{ownerId}` | `findByOwnerId` | `200`, `404` |

### Sample Walkthrough (`curl`)
```bash
# 1. Create Media Lab Lending Desk
curl -s -X POST http://localhost:8080/api/profiles \
  -H "Content-Type: application/json" \
  -d '{"deskName":"Media Lab Lending Desk","email":"media-desk@example.test","equipmentSummary":"Camera and audio equipment","tags":["media"]}'

# 2. Create Camera CAM-014 under ownerId 1
curl -s -X POST http://localhost:8080/api/listings \
  -H "Content-Type: application/json" \
  -d '{"assetName":"Camera CAM-014","description":"Mirrorless camera kit with battery and bag","tags":["camera"],"ownerId":1}'

# 3. Mixed-case tag search
curl -s "http://localhost:8080/api/profiles/search?tag=MeDiA"
curl -s "http://localhost:8080/api/listings/search?tag=CAMERA"

# 4. Retrieve listings by owner
curl -s http://localhost:8080/api/listings/by-owner/1
```

---

## Verification Results

Ran `./mvnw -B verify`:
- `CampusEquipmentLendingLab02IntegrationTest` — **1/1 passed** (`0 failures, 0 errors, 0 skipped`)
- Covers: create (`201`), duplicate email (`409`), mixed-case distinct tag search, empty results (`[]`), owner lookup & unknown owner (`404`), `PUT` full replace, `PATCH` partial update with explicit `null` preservation, blank input (`400`), missing record (`404`), and invalid email (`400`).
