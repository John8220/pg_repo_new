package com.pgmanagement.staff.web;

import com.pgmanagement.staff.domain.Assignment;
import com.pgmanagement.staff.domain.AssignmentType;
import com.pgmanagement.staff.domain.StaffMember;
import com.pgmanagement.staff.domain.StaffRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class StaffDtos {

    private StaffDtos() {
    }

    public record CreateRequest(
            @NotBlank String userId,
            @NotBlank @Size(max = 32) String employeeCode,
            @NotBlank @Size(max = 120) String name,
            @NotNull StaffRole role) {
    }

    public record RenameRequest(@NotBlank @Size(max = 120) String name) {
    }

    public record RoleRequest(@NotNull StaffRole role) {
    }

    public record AssignRequest(@NotNull AssignmentType type, @NotBlank String refId) {
    }

    public record StaffResponse(String id, String userId, String employeeCode, String name, StaffRole role,
                                boolean active, Instant createdAt, Instant updatedAt) {

        public static StaffResponse from(StaffMember m) {
            return new StaffResponse(m.getId(), m.getUserId(), m.getEmployeeCode(), m.getName(), m.getRole(),
                    m.isActive(), m.getCreatedAt(), m.getUpdatedAt());
        }
    }

    public record AssignmentResponse(String id, String staffId, AssignmentType type, String refId, String assignedBy,
                                     Instant assignedAt, Instant unassignedAt) {

        public static AssignmentResponse from(Assignment a) {
            return new AssignmentResponse(a.getId(), a.getStaffId(), a.getType(), a.getRefId(), a.getAssignedBy(),
                    a.getAssignedAt(), a.getUnassignedAt());
        }
    }
}
