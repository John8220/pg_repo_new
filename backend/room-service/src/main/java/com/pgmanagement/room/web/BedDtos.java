package com.pgmanagement.room.web;

import com.pgmanagement.room.domain.AllocationStatus;
import com.pgmanagement.room.domain.Bed;
import com.pgmanagement.room.domain.BedAllocation;
import com.pgmanagement.room.domain.BedStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class BedDtos {

    private BedDtos() {
    }

    public record AllocateRequest(@NotBlank @Size(max = 64) String residentId) {
    }

    public record ReleaseRequest(@NotBlank @Size(max = 64) String residentId) {
    }

    /** Only AVAILABLE and MAINTENANCE are accepted; the service rejects OCCUPIED. */
    public record BedStatusRequest(@NotNull BedStatus status) {
    }

    public record BedResponse(String id, String roomId, String bedNumber,
                              BedStatus status, String currentResidentId) {

        public static BedResponse from(Bed bed) {
            return new BedResponse(bed.getId(), bed.getRoomId(), bed.getBedNumber(),
                    bed.getStatus(), bed.getCurrentResidentId());
        }
    }

    public record AllocationResponse(String allocationId, String bedId, String roomId, String residentId,
                                     AllocationStatus status, Instant allocatedAt, Instant releasedAt) {

        public static AllocationResponse from(BedAllocation allocation) {
            return new AllocationResponse(allocation.getId(), allocation.getBedId(), allocation.getRoomId(),
                    allocation.getResidentId(), allocation.getStatus(),
                    allocation.getAllocatedAt(), allocation.getReleasedAt());
        }
    }
}
