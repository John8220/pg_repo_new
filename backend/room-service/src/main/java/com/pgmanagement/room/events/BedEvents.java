package com.pgmanagement.room.events;

import java.time.Instant;

/**
 * Payloads for the bed events. These are the contract consumers rely on. Changing a field needs a new eventVersion.
 */
public final class BedEvents {

    private BedEvents() {
    }

    /** EventType.BED_ALLOCATED */
    public record BedAllocated(
            String allocationId,
            String bedId,
            String roomId,
            String residentId,
            Instant allocatedAt) {
    }

    /** EventType.BED_RELEASED */
    public record BedReleased(
            String allocationId,
            String bedId,
            String roomId,
            String residentId,
            Instant releasedAt) {
    }
}
