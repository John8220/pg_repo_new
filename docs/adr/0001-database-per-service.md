# ADR 0001: Database per service

**Status:** Accepted

## Context
The system has eleven services with separate responsibilities. Shared databases would couple their schemas and let one service read or write another's data.

## Decision
Each service owns its own MongoDB database (`auth_db`, `resident_db`, and so on). No service reads another's collections. Cross-service data is obtained through API calls or carried in event payloads as snapshots.

## Consequences
- Some data is duplicated (for example, room code in `cleaning_tasks`). This is intentional.
- Queries that span services are composed at the API layer, not in the database.
- Each database needs its own outbox and processed-events collections.
