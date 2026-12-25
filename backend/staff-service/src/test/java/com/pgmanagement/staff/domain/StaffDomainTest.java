package com.pgmanagement.staff.domain;

import com.pgmanagement.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StaffDomainTest {

    private static final Instant NOW = Instant.parse("2026-01-10T09:00:00Z");

    @Test
    void roleMatrixMatchesTheWorkTheyCanTake() {
        assertThat(StaffRole.HOUSEKEEPING_STAFF.canTake(AssignmentType.HOUSEKEEPING_TASK)).isTrue();
        assertThat(StaffRole.HOUSEKEEPING_STAFF.canTake(AssignmentType.WORK_ORDER)).isFalse();
        assertThat(StaffRole.MAINTENANCE_STAFF.canTake(AssignmentType.WORK_ORDER)).isTrue();
        assertThat(StaffRole.MANAGER.canTake(AssignmentType.WORK_ORDER)).isFalse();
    }

    @Test
    void newMemberIsActiveAndTrimmed() {
        StaffMember member = StaffMember.create("user-1", "EMP-001", "  Ravi  ", StaffRole.MAINTENANCE_STAFF, NOW);

        assertThat(member.isActive()).isTrue();
        assertThat(member.getName()).isEqualTo("Ravi");
    }

    @Test
    void nameAndUserAreRequired() {
        assertThatThrownBy(() -> StaffMember.create("user-1", "EMP-001", " ", StaffRole.ADMIN, NOW))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> StaffMember.create(null, "EMP-001", "Ravi", StaffRole.ADMIN, NOW))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void inactiveMemberCannotBeAssigned() {
        StaffMember member = StaffMember.create("user-1", "EMP-001", "Ravi", StaffRole.MAINTENANCE_STAFF, NOW);
        member.deactivate(NOW);

        assertThatThrownBy(member::requireActive).isInstanceOf(BusinessException.class);
    }

    @Test
    void assignmentStaysOpenUntilClosedOnce() {
        Assignment assignment = Assignment.open("staff-1", AssignmentType.WORK_ORDER, "wo-1", "manager-1", NOW);
        assertThat(assignment.isOpen()).isTrue();

        assignment.close(NOW.plusSeconds(60));
        assertThat(assignment.isOpen()).isFalse();
        assertThatThrownBy(() -> assignment.close(NOW.plusSeconds(120)))
                .isInstanceOf(BusinessException.class);
    }
}
