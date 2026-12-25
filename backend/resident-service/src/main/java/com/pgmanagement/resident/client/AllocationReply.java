package com.pgmanagement.resident.client;

import java.time.Instant;

/** The Room Service's allocation response, as far as this service needs it. */
public record AllocationReply(
        String allocationId,
        String bedId,
        String roomId,
        String residentId,
        String status,
        Instant allocatedAt,
        Instant releasedAt) {
}
