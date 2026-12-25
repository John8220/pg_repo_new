package com.pgmanagement.resident.events;

import java.time.LocalDate;

/** Payloads for the resident events. Consumers depend on these fields, so changes need a new eventVersion. */
public final class ResidentEvents {

    private ResidentEvents() {
    }

    /** EventType.RESIDENT_CHECKED_IN. Payment uses it to generate the first rent invoice. */
    public record ResidentCheckedIn(
            String residentId,
            String fullName,
            String roomId,
            String bedId,
            String allocationId,
            LocalDate checkInDate) {
    }

    /** EventType.RESIDENT_CHECKED_OUT. Payment settles the account and Notification informs the resident. */
    public record ResidentCheckedOut(
            String residentId,
            String roomId,
            String bedId,
            LocalDate checkOutDate) {
    }
}
