package com.pgmanagement.staff.domain;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** A staff member. Matches "staff" in staff_db. userId links to the login account. */
@Document(collection = "staff")
public class StaffMember {

    @Id
    private String id;

    private String userId;
    private String employeeCode;
    private String name;
    private StaffRole role;
    private boolean active;
    private Instant createdAt;
    private Instant updatedAt;

    @Version
    private Long version;

    protected StaffMember() {
        // for Spring Data
    }

    public static StaffMember create(String userId, String employeeCode, String name, StaffRole role, Instant now) {
        StaffMember member = new StaffMember();
        member.userId = requireText(userId, "A user account is required");
        member.employeeCode = requireText(employeeCode, "An employee code is required");
        member.name = requireText(name, "A name is required");
        member.role = requireRole(role);
        member.active = true;
        member.createdAt = now;
        member.updatedAt = now;
        return member;
    }

    public void rename(String newName, Instant now) {
        this.name = requireText(newName, "A name is required");
        this.updatedAt = now;
    }

    public void changeRole(StaffRole newRole, Instant now) {
        this.role = requireRole(newRole);
        this.updatedAt = now;
    }

    public void deactivate(Instant now) {
        if (!active) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Staff member is already inactive");
        }
        this.active = false;
        this.updatedAt = now;
    }

    public void requireActive() {
        if (!active) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Staff member is inactive");
        }
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, message);
        }
        return value.trim();
    }

    private static StaffRole requireRole(StaffRole role) {
        if (role == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "A role is required");
        }
        return role;
    }

    public String getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public String getEmployeeCode() {
        return employeeCode;
    }

    public String getName() {
        return name;
    }

    public StaffRole getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
