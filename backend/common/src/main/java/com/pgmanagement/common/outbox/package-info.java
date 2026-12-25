/**
 * Transactional outbox building blocks. Services save an {@link com.pgmanagement.common.outbox.OutboxMessage}
 * in the same MongoDB transaction as the business change. A relay (added in Phase 7) publishes pending rows to Kafka.
 */
package com.pgmanagement.common.outbox;
