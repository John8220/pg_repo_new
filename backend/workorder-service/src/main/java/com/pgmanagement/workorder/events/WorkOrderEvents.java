package com.pgmanagement.workorder.events;

import com.pgmanagement.workorder.domain.Category;
import com.pgmanagement.workorder.domain.Priority;

import java.time.Instant;

/** Payloads this service publishes. Consumers depend on these field names. */
public final class WorkOrderEvents {

    private WorkOrderEvents() {
    }

    /** EventType.WORK_ORDER_CREATED. Notification tells management and the resident. */
    public record Created(String workOrderId, String ticketNo, String residentId, String roomId,
                          Category category, Priority priority, String title) {
    }

    /** EventType.WORK_ORDER_COMPLETED. Notification tells the resident the work is done. */
    public record Completed(String workOrderId, String ticketNo, String residentId, String roomId,
                            String technicianId, Instant completedAt) {
    }
}
