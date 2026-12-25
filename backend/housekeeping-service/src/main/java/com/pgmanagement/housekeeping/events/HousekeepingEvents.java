package com.pgmanagement.housekeeping.events;

import com.pgmanagement.housekeeping.domain.Priority;

import java.time.Instant;

/** Payloads this service publishes. Consumers depend on these field names. */
public final class HousekeepingEvents {

    private HousekeepingEvents() {
    }

    /** EventType.HOUSEKEEPING_TASK_CREATED. Notification tells the assigned staff member about the task. */
    public record TaskCreated(String taskId, String roomId, String roomCode, Priority priority, Instant scheduledFor) {
    }
}
