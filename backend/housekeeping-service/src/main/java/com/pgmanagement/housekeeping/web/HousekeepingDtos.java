package com.pgmanagement.housekeeping.web;

import com.pgmanagement.housekeeping.domain.CleaningStatus;
import com.pgmanagement.housekeeping.domain.CleaningTask;
import com.pgmanagement.housekeeping.domain.Priority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class HousekeepingDtos {

    private HousekeepingDtos() {
    }

    public record CreateRequest(
            @NotBlank @Size(max = 64) String roomId,
            @Size(max = 20) String roomCode,
            @NotNull Priority priority,
            Instant scheduledFor) {
    }

    public record AssignRequest(@NotBlank @Size(max = 64) String staffId) {
    }

    public record CompleteRequest(@Size(max = 500) String remarks) {
    }

    public record CancelRequest(@NotBlank @Size(max = 300) String reason) {
    }

    public record TaskResponse(String id, String roomId, String roomCode, String assignedStaffId,
                               CleaningStatus status, Priority priority, Instant scheduledFor, Instant startedAt,
                               Instant completedAt, String completionRemarks, String cancelReason) {

        public static TaskResponse from(CleaningTask t) {
            return new TaskResponse(t.getId(), t.getRoomId(), t.getRoomCode(), t.getAssignedStaffId(),
                    t.getStatus(), t.getPriority(), t.getScheduledFor(), t.getStartedAt(), t.getCompletedAt(),
                    t.getCompletionRemarks(), t.getCancelReason());
        }
    }
}
