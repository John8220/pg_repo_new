package com.pgmanagement.workorder.web;

import com.pgmanagement.workorder.domain.Category;
import com.pgmanagement.workorder.domain.Priority;
import com.pgmanagement.workorder.domain.WorkOrder;
import com.pgmanagement.workorder.domain.WorkOrderStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class WorkOrderDtos {

    private WorkOrderDtos() {
    }

    public record CreateRequest(
            @NotBlank String residentId,
            @NotBlank String roomId,
            @NotNull Category category,
            @NotNull Priority priority,
            @NotBlank @Size(max = 120) String title,
            @Size(max = 2000) String description) {
    }

    public record AssignRequest(@NotBlank String technicianId) {
    }

    public record PriorityRequest(@NotNull Priority priority) {
    }

    public record CompleteRequest(@Size(max = 1000) String remarks) {
    }

    public record CancelRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record HistoryItem(WorkOrderStatus status, Instant at, String byUserId, String note) {
    }

    public record WorkOrderResponse(String id, String ticketNo, String residentId, String roomId,
                                    Category category, Priority priority, String title, String description,
                                    WorkOrderStatus status, String technicianId, String completionRemarks,
                                    String cancelReason, Instant createdAt, Instant updatedAt,
                                    Instant completedAt, List<HistoryItem> history) {

        public static WorkOrderResponse from(WorkOrder o) {
            return new WorkOrderResponse(o.getId(), o.getTicketNo(), o.getResidentId(), o.getRoomId(),
                    o.getCategory(), o.getPriority(), o.getTitle(), o.getDescription(), o.getStatus(),
                    o.getTechnicianId(), o.getCompletionRemarks(), o.getCancelReason(), o.getCreatedAt(),
                    o.getUpdatedAt(), o.getCompletedAt(),
                    o.getHistory().stream()
                            .map(h -> new HistoryItem(h.status(), h.at(), h.byUserId(), h.note()))
                            .toList());
        }
    }
}
