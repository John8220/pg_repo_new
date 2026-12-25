package com.pgmanagement.common.outbox;

public enum OutboxStatus {
    /** Written in the same transaction as the business change; not yet published. */
    PENDING,
    /** Published to Kafka and acknowledged. */
    SENT,
    /** Publishing failed repeatedly; needs investigation. */
    FAILED
}
