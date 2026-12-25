# ADR 0002: Transactional outbox and idempotent consumers

**Status:** Accepted

## Context
A service that saves to MongoDB and then publishes to Kafka can fail between the two steps. Publishing first has the same problem in reverse. Both lead to lost or phantom events.

## Decision
- Write the business change and an `outbox` row in the same MongoDB transaction.
- A relay publishes `PENDING` outbox rows to Kafka and marks them `SENT`. Delivery is at-least-once.
- Consumers insert `eventId` into `processed_events` in the same transaction as their side effects. A duplicate is skipped.
- `processed_events` records expire after 30 days, which is longer than the retry window.

## Consequences
- Requires a MongoDB replica set for transactions.
- Consumers must tolerate reordering across aggregates, since ordering is guaranteed only within one message key.
- Failed relays retry, and after a set number of attempts a row is marked `FAILED` for manual handling. Dead-letter topics handle failed consumers.
