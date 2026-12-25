# ADR 0004: Orchestrated saga for bed assignment and check-in

**Status:** Accepted (implemented in Phase 6)

## Context
Check-in touches two services: Room must allocate the bed, and Resident must record the check-in. If one succeeds and the other fails, the system is inconsistent.

## Decision
Resident Service orchestrates the saga and stores its state in `saga_instances`.

1. Create a `saga_instances` row with step `ALLOCATE_BED`.
2. Call Room over Feign to allocate the bed. A 409 stops the saga with no compensation needed.
3. In one local transaction, set the resident to `CHECKED_IN`, append to history, write the `ResidentCheckedIn` outbox row, and mark the saga `COMPLETED`.
4. If step 3 fails, call Room to release the bed and mark the saga `COMPENSATED`.

Downstream reactions (rent generation, notifications) are choreographed through Kafka.

## Consequences
- Compensation is a best-effort release call. If it also fails, the saga stays `RUNNING` and a scheduled job retries it.
- Check-out uses the same pattern: release the bed first, then commit the local change.
