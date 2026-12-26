# Smart PG & Hostel Management System

Microservices-based PG and hostel management. Backend: Spring Boot 3 on Java 17. Frontend: Angular (Phase 11).

## Status

| Phase | Scope | Status |
|---|---|---|
| 0 | Architecture and design | Approved |
| 1 | Repo layout, ADRs, parent POM, `common` module, MongoDB schema bootstrap | Done |
| 2 | Eureka Discovery Server | Done |
| 3 | API Gateway (routing, JWT verification, role rules, identity headers, rate limiting) | Done |
| 4 | Authentication Service (login, refresh rotation, RS256 access tokens, user admin) | Done |
| 5 | Room Management Service (rooms, beds, occupancy, atomic allocation and release) | Done |
| 6 | Resident Service (profiles, check-in and check-out sagas, history, saga sweeper) | Done |
| 7 | Kafka messaging (outbox relay, dead-letter topics, idempotent inbox, event contract tests) | Done |
| 8 | Attendance Service and Payment Service (daily attendance, rent plans, prorated invoices, partial payments, receipts, overdue) | Done |
| 9 | Housekeeping Service and Work Order Service (cleaning tasks, assignment, reports; maintenance complaints, lifecycle, history) | Done |
| 10 | Staff Service and Notification Service (staff records, roles, assignment history; email for check-ins, rent, overdue, cleaning and work orders) | Done |
| 11 | Angular 19 admin frontend: sign-in, guards, interceptor, responsive shell, lazy routes for all 10 sections, Work Orders live. Nine sections are placeholders | Partly done, 7 unit tests pass |
| 14 | Dockerfiles for all 11 services, full Compose stack with health checks and dependency ordering (not yet built; see the Docker section) | Done, unverified |

## Layout

```
backend/
  pom.xml            parent POM (versions, Java 17, Spring Boot 3.5, Spring Cloud 2025.0)
  eureka-server/     Phase 2: service registry on port 8761
  common/            shared library: ProblemDetail handling, event envelope, outbox, idempotency
  room-service/      Phase 5: rooms, beds, atomic allocation on port 8083
  resident-service/  Phase 6: residents and the check-in saga on port 8082
  attendance-service/ Phase 8: daily attendance and monthly reports on port 8084
  payment-service/   Phase 8: rent plans, invoices, payments and receipts on port 8085
  housekeeping-service/ Phase 9: cleaning tasks and reports on port 8086
  workorder-service/ Phase 9: maintenance complaints and their lifecycle on port 8087
  staff-service/     Phase 10: staff records, roles and assignment history on port 8088
  notification-service/ Phase 10: email from events, with retry on port 8089
infra/
  docker-compose.yml MongoDB replica set and schema bootstrap
  mongo/scripts/     init-schema.js: collections, $jsonSchema validators, indexes for all 9 databases
docs/
  architecture.md    services, databases, communication, reliability patterns
  adr/               architecture decision records
```

## Run the full stack with Docker (Phase 14)

1. Start Docker Desktop.
2. Create the JWT key pair once. The files stay out of git (`infra/secrets/` is ignored):
   ```
   mkdir -p infra/secrets/jwt
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out infra/secrets/jwt/private.pem
   openssl rsa -pubout -in infra/secrets/jwt/private.pem -out infra/secrets/jwt/public.pem
   ```
3. Optional: set `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` (at least 12 characters) to create the first admin.
4. Build and start everything:
   ```
   docker compose -f infra/docker-compose.yml up -d --build
   ```
5. Check the services: Eureka at http://localhost:8761 (user `eureka`, password `eureka-dev-only` unless you set `EUREKA_PASSWORD`), the gateway at http://localhost:8080, and MailHog at http://localhost:8025.

Each service has a Dockerfile in its own folder. The build context is `backend/`, and the image is built with Maven and run on a JRE 17 base as a non-root user. Each container has a health check, and the services start in order: MongoDB, the schema job, Kafka, Eureka, then the services.

**Not yet verified.** Docker Desktop was not running when this was written, so no image has been built and the stack has not been started. `docker compose config` validates the file, but the base image tags (`maven:3.9.9-eclipse-temurin-17`, `eclipse-temurin:17-jre`, `mailhog/mailhog:v1.0.1`) have not been pulled.

## Angular admin frontend (Phase 11)

Location: `frontend/`. Angular 19 (standalone components, Angular Material 19), run with `npm start` from that folder. The app talks to the gateway at `http://localhost:8080` (set in `src/environments/environment.ts`).

- **Sign-in** with Reactive Forms. Tokens are kept in localStorage for now. An httpOnly cookie is the safer choice and is planned.
- **Interceptor:** adds the bearer token to gateway calls. On a 401 it refreshes the token once and retries. If the refresh fails, the user is sent to sign-in.
- **Guards:** `authGuard` requires sign-in. `roleGuard` checks the section's roles. The server enforces the same rules.
- **Navigation:** the shell shows only the sections the user's roles allow. It collapses to a drawer on narrow screens.
- **Sections:** all ten are routed and lazy-loaded. Work Orders lists live data from the API. The other nine show placeholder pages.
- **Tests:** 7 unit tests for token parsing, role-based navigation, and the root component. All pass in headless Chrome.

**Not yet built:** the other nine section pages, the Angular interceptor and guard specs, and the Material theme beyond the default. The initial bundle is about 520 kB, against a 600 kB warning budget, mostly from Material.

## Build and test the backend

Requires JDK 17 and Maven 3.9+.

```bash
cd backend
mvn clean verify
```

## Start MongoDB with the schema

Requires Docker Desktop.

```bash
cd infra
docker compose up -d mongo mongo-init
docker compose logs mongo-init
```

`mongo-init` runs once. It initiates the `rs0` replica set, waits for a primary, and applies `init-schema.js`. Re-running it is safe.

Redis (used by the gateway for rate limiting) is in the same Compose file: `docker compose up -d redis`.

## Room Management Service

`backend/room-service` on port 8083. Owns `room_db`. Requires MongoDB (replica set), Eureka, and the Auth Service's public key.

**Rules**
- Creating a room creates its beds (`B01`, `B02`, ...). Capacity equals the bed count and is fixed after creation. Rooms are deactivated, not deleted.
- A bed moves to OCCUPIED only through a conditional update (`status = AVAILABLE`), so two concurrent requests cannot both win. The database's partial unique indexes back this up: one active allocation per bed, one bed per resident.
- Allocating a bed to the resident who already holds it returns 200 with the existing record and writes no second event. A 201 means a new allocation. This replaces the `Idempotency-Key` header in the design: the state itself makes the request idempotent.
- Release succeeds only if the bed is occupied by the named resident.
- An OCCUPIED bed cannot be sent to maintenance, and OCCUPIED cannot be set directly. Only allocation occupies a bed.
- `BED_ALLOCATED` and `BED_RELEASED` events are written to the outbox in the same transaction. The relay that publishes them to Kafka arrives in Phase 7.

**Endpoints** (write operations: ADMIN or MANAGER)
- `POST /api/rooms`, `GET /api/rooms?floor=&type=&page=&size=`, `GET /api/rooms/{id}`, `PUT /api/rooms/{id}`, `DELETE /api/rooms/{id}`
- `GET /api/rooms/{id}/beds`, `GET /api/rooms/{id}/occupancy`
- `GET /api/beds/available?type=`, `GET /api/beds/{bedId}`
- `POST /api/beds/{bedId}/allocate` `{residentId}`, `POST /api/beds/{bedId}/release` `{residentId}`
- `PATCH /api/beds/{bedId}/status` `{status: AVAILABLE | MAINTENANCE}`
- `GET /api/beds/allocations/active?residentId=`

## Resident Service

`backend/resident-service` on port 8082. Owns `resident_db`. Calls the Room Service through Feign, wrapped in a circuit breaker and retry (`RoomGateway`).

**Check-in saga** (ADR 0004). The steps are not in one database transaction, since they span two services.
1. Check the resident is REGISTERED and no check-in is already running. Refuse a future date.
2. Record a RUNNING saga, then allocate the bed in the Room Service.
3. Record the check-in locally in one transaction: resident state, history line, saga COMPLETED, `RESIDENT_CHECKED_IN` in the outbox.
4. If step 3 fails, release the bed (compensation). The saga becomes COMPENSATED.

A refusal from the Room Service (for example the bed is taken) fails the saga without a release. An outage releases the bed best-effort, since the outcome is unknown. If that release also fails, the saga is FAILED and the bed needs a manual release.

**Check-out.** Release the bed first, then record the check-out. A bed the resident no longer holds counts as already released, so a retry after a partial failure completes the check-out. If the Room Service is down, the resident stays checked in and the caller retries.

**Saga sweeper.** Every minute, RUNNING sagas older than 5 minutes are marked FAILED and logged with their bed ID. This covers a process that died mid-saga. It does not release the bed, because background work has no service credential yet.

**Rules**
- The ID-proof number is stored masked (last four characters). The full number is never persisted.
- A resident has at most one stay at a time: check-in requires REGISTERED, check-out requires CHECKED_IN.
- Check-out and check-in dates may not be in the future, and check-out may not precede check-in.
- Profile edits use optimistic locking (`@Version`), so a concurrent check-in cannot be overwritten.

**Endpoints** (ADMIN or MANAGER)
- `POST /api/residents`, `GET /api/residents?status=&page=&size=`, `GET /api/residents/active`
- `GET /api/residents/{id}`, `PUT /api/residents/{id}`, `GET /api/residents/{id}/history`
- `POST /api/residents/{id}/check-in` `{bedId, checkInDate?}`
- `POST /api/residents/{id}/check-out` `{checkOutDate?}`

**Not yet verified live.** The tests mock the repositories, the Room Service, and Feign. Mongo transactions, the list queries, and the real inter-service call through Eureka need a run with MongoDB, Eureka, and room-service up.

## Kafka messaging

Every service that writes events uses the same path, implemented in `pg-common`.

1. **Write.** `OutboxWriter` saves an `outbox` row in the same MongoDB transaction as the business change.
2. **Publish.** `OutboxRelay` runs every second, sends PENDING rows to their topic (key = aggregate ID), and marks them SENT after the broker acknowledges. It stops a batch at the first failure so later events for the same aggregate cannot overtake it. A row that fails 10 times is marked FAILED and skipped.
3. **Consume.** A `@KafkaListener` calls `InboxProcessor.handleOnce(consumer, eventId, sideEffects)`. The check, the side effects and the `processed_events` record share one transaction, so a redelivered event is skipped. The consumer name is part of the key, so two consumers in one service can handle the same event.
4. **Failure.** A listener that throws is retried three times, one second apart. Then the record goes to `<topic>.DLT`. Unparseable messages go straight to the dead-letter topic.

**Topics** (declared at startup by `KafkaTopicsConfig`, each with a `.DLT`): `resident.events`, `room.events`, `payment.events`, `housekeeping.events`, `workorder.events`.

**Settings.** Each service reads `KAFKA_BOOTSTRAP_SERVERS` (default `localhost:9092`). Producers use `acks=all` with idempotence on. `pg.outbox.relay.enabled=false` turns the relay off. `KAFKA_PARTITIONS` and `KAFKA_REPLICAS` set topic shape.

**Start the broker.** `docker compose -f infra/docker-compose.yml up -d kafka`. The Compose file runs a single-node KRaft broker (no ZooKeeper).

**Repository scanning.** The outbox and idempotency repositories live in `pg-common`. `MessagingRepositoriesConfig` enables Mongo repository scanning for every service. Before this phase none of the services registered them, so `OutboxWriter` could not start.

**Tests.** `OutboxRelayKafkaTest` runs the relay against an in-JVM Kafka broker (no Docker): ordering, an unreachable broker, a poison row, and an empty outbox. `InboxProcessorTest` covers first delivery, redelivery, and per-consumer keys. `EventContractTest` pins the wire names, topics, and envelope fields that other services depend on. Room and Resident each have a full-context test, which starts the whole application to catch wiring mistakes.

**Not yet verified.** No service has a `@KafkaListener` yet; consumers arrive with Payment, Notification and the other services. The dead-letter path and the retry policy are configured but not exercised by a test. The Kafka image tag is not verified, since Docker is not running here. Testcontainers, which the brief asked for, will replace the in-JVM broker once Docker is available. If two replicas of one service run the relay, a row can be sent twice; consumers must deduplicate, which `InboxProcessor` does.

## Attendance Service

`backend/attendance-service` on port 8084. Owns `attendance_db`.

- One record per resident per day, enforced by a unique index. A second mark for the same day returns 409 `ATTENDANCE_ALREADY_MARKED`, whether it's a retry or a race.
- Statuses are PRESENT, ABSENT, and LEAVE. Dates can't be in the future (checked in the property's time zone).
- Bulk marking saves each entry on its own. It is not all-or-nothing. Residents already marked come back in `alreadyMarked`.
- The monthly report counts per resident. The attendance percentage is present days over days marked, so days nobody marked don't count against the resident. Leave is not counted as present.

**Endpoints** (ADMIN or MANAGER)
- `POST /api/attendance` `{residentId, date, status, remarks?}`
- `POST /api/attendance/bulk` `{date, entries: [{residentId, status, remarks?}]}`
- `GET /api/attendance?residentId=&from=&to=`, `GET /api/attendance/daily?date=`, `GET /api/attendance/report?month=yyyy-MM`

Not built: correcting a mark after it is saved, and checking that the resident is actually checked in (that would need a call to the Resident Service or a local copy of the roster).

## Payment Service

`backend/payment-service` on port 8085. Owns `payment_db`. Money is stored as whole paise.

**Rent plans.** A manager sets a resident's monthly rent (`PUT /api/rent/plans/{residentId}`). The plan's stay window is then set from the check-in and check-out events. Changing the rent applies to invoices issued after the change, not to ones already issued.

**Invoices and proration.**
- Check-in issues the check-in month's invoice, prorated from the check-in date. A stay that covers the whole month is charged exactly the monthly rent.
- The checkout day is not charged. Stay days run from check-in up to, but not including, checkout.
- Proration is days stayed over days in the month, rounded half-up to the paisa.
- Due date is the 5th of the billing month, or the check-in date if that is later.
- On checkout, the checkout month's invoice is reduced to the prorated amount. It never drops below what has already been paid. Refunds are a separate, manual step.

**Duplicate prevention.** One invoice per resident per month, enforced by a unique index. The monthly job skips residents already invoiced, so rerunning it is safe.

**Payments.**
- Partial payments are allowed. Overpayment is refused with 400.
- Each payment needs an idempotency key. A retry with the same key returns the original payment with 200 and records nothing new. A new payment returns 201.
- Each payment gets a receipt number (`RCT-yyyymmdd-XXXXXXXX`).

**Jobs.**
- On the 1st of each month at 00:05 (property time zone), invoices are generated for all active plans.
- Hourly, open invoices past their due date move to OVERDUE, and `PaymentOverdue` is published once per invoice.

**Events.** Published through the outbox: `RentGenerated`, `PaymentCompleted` (once per payment), `PaymentOverdue`. Consumed from `resident.events`: `ResidentCheckedIn` and `ResidentCheckedOut`, each through the inbox.

**Endpoints** (ADMIN or MANAGER)
- `PUT /api/rent/plans/{residentId}` `{monthlyRentMinor}`, `GET /api/rent/plans/{residentId}`
- `POST /api/rent/generate` `{month}`
- `GET /api/invoices?residentId=&month=&status=`, `GET /api/invoices/{id}`, `GET /api/invoices/summary?month=`
- `POST /api/invoices/{id}/payments` `{amountMinor, method, reference?, idempotencyKey}`
- `GET /api/invoices/{id}/payments`, `GET /api/residents/{residentId}/payments`, `GET /api/payments/{id}/receipt`

**Decisions not in the original design.** The design did not say where the rent amount comes from, so there is a rent plan per resident. The stay-day rule (checkout day free) and the due-date rule are also mine. Change either and the proration tests will show it.

**Not yet verified live.** The tests use mocks for the repositories, the outbox, and Mongo. They do not test real Mongo transactions, the unique indexes, the optimistic-lock conflicts, or the Kafka listener against a broker. Also, the scheduled jobs run once per instance, and the overdue job scans all open invoices each hour, which will need an index review at larger scale.

## Housekeeping Service

Port 8086, database `housekeeping_db`. Endpoints live under `/api/cleaning-tasks`.

- **Create** (ADMIN, MANAGER): one open task per room. A second request for the same room is refused, and a race is caught by the unique index on `activeRoomKey`. Emits `HousekeepingTaskCreated` through the outbox.
- **Assign** (ADMIN, MANAGER): sets the staff member. Staff IDs are user IDs from the token until the Staff Service links them.
- **Start and complete** (HOUSEKEEPING_STAFF, plus ADMIN and MANAGER): only the assigned staff member can act on a task. Managers and admins can act on any task. Completing requires a task in progress.
- **Cancel** (ADMIN, MANAGER): allowed while the task is open or in progress. It frees the room for a new task.
- **List and get** (ADMIN, MANAGER, HOUSEKEEPING_STAFF). Paged, filterable by status, staff, or room.
- **Report** (ADMIN, MANAGER): pending, completed, and cancelled counts for a date range, average minutes from start to completion, and completions per staff member.

**Not yet verified live.** The tests use mocks for MongoDB and the outbox. The unique index on `activeRoomKey` is untested against a real server.

## Work Order Service

Port 8087, database `workorder_db`. Endpoints live under `/api/work-orders`.

- **Lifecycle:** OPEN, then ASSIGNED, then IN_PROGRESS, then COMPLETED, then CLOSED. An open or assigned order can be CANCELLED. Priority can change until the order is finished.
- **Categories:** ELECTRICAL, PLUMBING, AC, INTERNET, FURNITURE. Priorities: LOW, MEDIUM, HIGH, URGENT.
- **Create** (ADMIN, MANAGER): assigns a ticket number of the form `WO-yyyyMMdd-XXXXXX`. Emits `WorkOrderCreated`. Residents cannot file yet, because no link exists from a login account to a resident record. Without that link, a resident could file against another resident's record.
- **Assign and priority** (ADMIN, MANAGER).
- **Start and complete** (MAINTENANCE_STAFF, plus ADMIN and MANAGER): only the assigned technician can act on an order. Completion requires remarks and emits `WorkOrderCompleted`.
- **Close and cancel** (ADMIN, MANAGER). Cancelling requires a reason. Closing requires a completed order.
- **History:** every change is appended with the status after the change, the user, the time, and a note. The full history is returned with each order.
- **Report** (ADMIN, MANAGER): counts by status and by category for a date range, and the average hours from report to completion.

**Not yet verified live.** The tests use mocks for MongoDB and the outbox. Residents' read access is still missing, and so is the link from a login account to a resident record.

## Staff Service

Port 8088, database `staff_db`. Endpoints live under `/api/staff`.

- **Staff records** (ADMIN creates and edits; ADMIN and MANAGER read). Each record links to a login account by `userId` and has a unique employee code.
- **Roles:** ADMIN, MANAGER, HOUSEKEEPING_STAFF, MAINTENANCE_STAFF. Only housekeeping staff can take cleaning tasks, and only maintenance staff can take work orders.
- **Assignments** (ADMIN, MANAGER): assigning an item closes the previous open assignment for it, so each item has one open holder. Unassign closes the open one.
- **Deactivate** (ADMIN): closes all of that person's open assignments and refuses further assignments.
- **Role change** is refused while the person holds open work.
- **History:** every assignment with who assigned it and when it ended.

**Not yet enforced across services.** The Housekeeping and Work Order services still keep their own assignee. This service records the history but does not yet check or push its assignments to them. Two concurrent assignments of the same item could both stay open; a unique index on open assignments would fix that.

## Notification Service

Port 8089, database `notification_db`. It has no public event endpoints. It listens to the resident, payment, housekeeping and work order topics, and every email is recorded.

- **Management messages** (check-ins, check-outs, overdue rent, cleaning tasks, work orders) go to the operations mailbox, `NOTIFICATION_OPS_RECIPIENT`.
- **Resident messages** (rent due) go to `residentEmail` on the event. **No producer sends that yet**, so these are recorded as FAILED with "No recipient address" until the Resident and Payment services add the field.
- **Failures** are recorded, not retried automatically. An admin can retry a failed email with `POST /api/notifications/{id}/retry`.
- **Duplicates:** the inbox skips a redelivered event, and a unique index on event and template stops a second email.
- **Log:** `GET /api/notifications?status=FAILED` shows the 50 most recent, for ADMIN and MANAGER.
- **Development mail:** MailHog in Compose catches everything on SMTP port 1025. Its inbox is at http://localhost:8025.

**Not yet verified live.** The tests use mocks for the mail sender, MongoDB and the inbox. Nothing has been sent through a real SMTP server, and the MailHog image tag `mailhog/mailhog:v1.0.1` has not been pulled.

## Authentication Service

`backend/auth-service` on port 8081. Owns `auth_db`. Requires MongoDB (replica set) and Eureka.

**Keys.** This service holds the private key and signs tokens. The gateway holds only the public key. Generate the pair once:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out secrets/jwt-private.pem
openssl rsa -pubout -in secrets/jwt-private.pem -out secrets/jwt-public.pem
```

`genpkey` writes PKCS#8, which the service requires. Start it with:

```bash
export JWT_PRIVATE_KEY_LOCATION=file:secrets/jwt-private.pem
export JWT_PUBLIC_KEY_LOCATION=file:secrets/jwt-public.pem
export BOOTSTRAP_ADMIN_EMAIL=admin@example.com
export BOOTSTRAP_ADMIN_PASSWORD='choose-a-long-passphrase'   # 12+ characters
java -jar backend/auth-service/target/auth-service-0.1.0-SNAPSHOT.jar
```

The first ADMIN is created only when `users` is empty. Unset the bootstrap variables after the first start.

**Endpoints**
- `POST /api/auth/login` `{email, password}` returns `{accessToken, refreshToken, tokenType, expiresIn}`. Unknown email and wrong password return the same 401 `INVALID_CREDENTIALS`.
- `POST /api/auth/refresh` `{refreshToken}` rotates the pair. Presenting an already-rotated token revokes all of that user's sessions.
- `POST /api/auth/logout` `{refreshToken}` returns 204. Idempotent.
- `POST /api/auth/users` (ADMIN) `{email, password (12+), roles}` returns 201.
- `GET /api/auth/me` returns the identity in the bearer token.

Access tokens last 15 minutes and refresh tokens 7 days. Refresh tokens are stored only as SHA-256 hashes. Passwords use BCrypt (cost 12).

## API Gateway

`backend/api-gateway` is the single entry point on port 8080. Requires Eureka (port 8761) and Redis.

**JWT keys.** The Auth Service (Phase 4) signs access tokens with an RSA private key. The gateway needs only the public key. Generate a development pair once, outside the repo:

```bash
mkdir -p secrets
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out secrets/jwt-private.pem
openssl rsa -pubout -in secrets/jwt-private.pem -out secrets/jwt-public.pem
```

Start the gateway with:

```bash
export JWT_PUBLIC_KEY_LOCATION=file:secrets/jwt-public.pem
java -jar backend/api-gateway/target/api-gateway-0.1.0-SNAPSHOT.jar
```

`secrets/` is git-ignored. The gateway refuses to start without the key.

**Behaviour**
- `/api/auth/login` and `/api/auth/refresh` are public. Everything else requires `Authorization: Bearer <token>`.
- Missing, expired, wrongly-issued, or wrongly-signed tokens get 401 `UNAUTHENTICATED`.
- `/api/notifications/**` and `/api/staff/**` require ADMIN or MANAGER. Other roles get 403 `ACCESS_DENIED`. Services still enforce finer rules.
- The gateway strips any client-sent `X-User-Id` / `X-User-Roles` and sets them from the verified token. Services read these headers.
- Routes are listed in `api-gateway/src/main/resources/application.yml`. Services are resolved by name through Eureka (`lb://resident-service`, and so on). A route with no registered instance returns 503.
- Rate limit: 20 requests per second per client IP, burst 40. If Redis is down the limiter fails open, so requests still flow.
- Liveness probe: `/actuator/health/liveness`. Use this for Docker health checks. The default `/actuator/health` also reports Redis.

Connection string for local services: `mongodb://localhost:27017/<db>?replicaSet=rs0&directConnection=true`
