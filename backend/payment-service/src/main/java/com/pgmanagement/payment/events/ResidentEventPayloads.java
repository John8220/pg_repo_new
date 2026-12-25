package com.pgmanagement.payment.events;

import java.time.LocalDate;

/**
 * The resident events this service reads. Copies of the fields it needs, not shared classes: services do not depend
 * on each other's code. Unknown fields are ignored, so the Resident Service can add fields without breaking this.
 */
public final class ResidentEventPayloads {

    private ResidentEventPayloads() {
    }

    /** EventType.RESIDENT_CHECKED_IN. */
    public record CheckedIn(String residentId, String fullName, String roomId, String bedId,
                            String allocationId, LocalDate checkInDate) {
    }

    /** EventType.RESIDENT_CHECKED_OUT. */
    public record CheckedOut(String residentId, String roomId, String bedId, LocalDate checkOutDate) {
    }
}
