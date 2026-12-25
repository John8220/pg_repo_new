# Architecture

Phase 1 reference. The full rationale is in the design approved before Phase 1 and in the [ADRs](adr/).

## Services

| Service | Port | MongoDB database | Owns |
|---|---|---|---|
| API Gateway | 8080 | none (Redis for rate limiting) | routing, JWT validation |
| Eureka Server | 8761 | none | service registry |
| Auth | 8081 | `auth_db` | users, credentials, refresh tokens |
| Resident | 8082 | `resident_db` | residents, check-in and check-out saga, history |
| Room | 8083 | `room_db` | rooms, beds, bed allocations |
| Attendance | 8084 | `attendance_db` | daily attendance |
| Payment | 8085 | `payment_db` | rent invoices, payments, receipts |
| Housekeeping | 8086 | `housekeeping_db` | cleaning tasks |
| Work Order | 8087 | `workorder_db` | complaints, work orders, history |
| Staff | 8088 | `staff_db` | staff profiles, assignments |
| Notification | 8089 | `notification_db` | notification log |
| Angular Admin | 4200 (dev) / 80 (nginx) | none | admin UI |

Rules:

- Each service reads and writes only its own database.
- Services refer to other services' entities by ID. They never join across databases.
- Cross-service reads use OpenFeign. Cross-service state changes use Kafka events.

## Communication

```
Synchronous (OpenFeign, Resilience4j):
  Resident  -> Room          allocate / release bed
  Attendance -> Resident     active resident list
  Payment   -> Resident      name and contact for invoices
  Housekeeping -> Room       room code and floor
  WorkOrder -> Resident      snapshot at complaint creation
  Staff     -> Auth          create login

Asynchronous (Kafka, via outbox):
  resident.events     ResidentCheckedIn, ResidentCheckedOut
  room.events         BedAllocated, BedReleased
  payment.events      RentGenerated, PaymentCompleted, PaymentOverdue
  housekeeping.events HousekeepingTaskCreated
  workorder.events    WorkOrderCreated, WorkOrderCompleted
```

Every event is wrapped in `EventEnvelope` (see `backend/common`). The message key is the aggregate ID, so events for one aggregate stay in order.

## Reliability patterns

- **Transactional outbox.** A business change and its outbox row are written in one MongoDB transaction. A relay publishes outbox rows to Kafka (Phase 7).
- **Idempotent consumers.** Each consumer records `eventId` in `processed_events` in the same transaction as its side effects. Redeliveries are skipped.
- **Orchestrated saga for check-in.** Resident Service allocates the bed in Room, then commits the check-in locally. If the local commit fails, it releases the bed (compensation). See [ADR 0004](adr/0004-orchestrated-check-in-saga.md).
- **Database guarantees.** Partial unique indexes enforce one active allocation per bed, one bed per resident, one attendance row per resident per day, and one invoice per resident per month.

## API Gateway (Phase 3)

- Single entry point. Routes are resolved through Eureka (`lb://service-name`).
- Verifies RS256 JWTs with the Auth Service's public key. The gateway never holds the private key.
- Coarse role rules at the edge. Services repeat fine-grained checks.
- Strips client-sent `X-User-Id` / `X-User-Roles` and sets them from the verified token. Services trust these headers because the gateway is the only route in.
- Per-IP rate limiting through Redis, failing open if Redis is unavailable.
- Reactive (WebFlux). It does not depend on `pg-common`, which is Spring MVC.

## Errors

All errors are RFC 7807 `ProblemDetail` responses with `code`, `traceId`, and optional `errors` (field-level). Stable codes live in `ErrorCode`.

## Database schema

The schema is defined in `infra/mongo/scripts/init-schema.js`. It creates each collection with a `$jsonSchema` validator and its indexes. Run it through Docker Compose (`mongo-init`) or manually against a replica set.
