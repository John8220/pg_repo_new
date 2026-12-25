package com.pgmanagement.staff.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.staff.domain.Assignment;
import com.pgmanagement.staff.domain.AssignmentRepository;
import com.pgmanagement.staff.domain.AssignmentType;
import com.pgmanagement.staff.domain.StaffMember;
import com.pgmanagement.staff.domain.StaffMemberRepository;
import com.pgmanagement.staff.domain.StaffRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-10T09:00:00Z");

    @Mock
    private StaffMemberRepository staff;
    @Mock
    private AssignmentRepository assignments;
    @Mock
    private MongoTemplate mongo;

    private StaffService service;

    @BeforeEach
    void setUp() {
        service = new StaffService(staff, assignments, mongo, Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
    }

    private static StaffMember member(StaffRole role) {
        return StaffMember.create("user-1", "EMP-001", "Ravi", role, NOW);
    }

    @Test
    void housekeepingStaffCannotTakeAWorkOrder() {
        when(staff.findById("s-1")).thenReturn(Optional.of(member(StaffRole.HOUSEKEEPING_STAFF)));

        assertThatThrownBy(() -> service.assign("s-1", AssignmentType.WORK_ORDER, "wo-1", "manager-1"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void reassigningClosesThePreviousOpenAssignmentForTheSameItem() {
        when(staff.findById("s-2")).thenReturn(Optional.of(member(StaffRole.MAINTENANCE_STAFF)));
        Assignment previous = Assignment.open("s-1", AssignmentType.WORK_ORDER, "wo-1", "manager-1", NOW);
        when(assignments.findFirstByRefIdAndUnassignedAtIsNull("wo-1")).thenReturn(Optional.of(previous));

        service.assign("s-2", AssignmentType.WORK_ORDER, "wo-1", "manager-1");

        assertThat(previous.isOpen()).isFalse();
        verify(assignments).save(previous);
        verify(assignments, times(2)).save(any(Assignment.class));
    }

    @Test
    void deactivatingClosesEveryOpenAssignment() {
        when(staff.findById("s-1")).thenReturn(Optional.of(member(StaffRole.MAINTENANCE_STAFF)));
        Assignment open = Assignment.open("s-1", AssignmentType.WORK_ORDER, "wo-1", "manager-1", NOW);
        when(assignments.findByStaffIdAndUnassignedAtIsNull("s-1")).thenReturn(List.of(open));

        service.deactivate("s-1");

        assertThat(open.isOpen()).isFalse();
        verify(staff).save(any(StaffMember.class));
    }

    @Test
    void roleCannotChangeWhileWorkIsOpen() {
        when(staff.findById("s-1")).thenReturn(Optional.of(member(StaffRole.HOUSEKEEPING_STAFF)));
        when(assignments.existsByStaffIdAndUnassignedAtIsNull("s-1")).thenReturn(true);

        assertThatThrownBy(() -> service.changeRole("s-1", StaffRole.MAINTENANCE_STAFF))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void unassignWithNoOpenAssignmentIsNotFound() {
        when(assignments.findFirstByRefIdAndUnassignedAtIsNull("wo-9")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.unassign("wo-9"))
                .isInstanceOf(BusinessException.class);
    }
}
