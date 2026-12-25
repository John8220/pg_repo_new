package com.pgmanagement.staff.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.web.PageResponse;
import com.pgmanagement.staff.domain.Assignment;
import com.pgmanagement.staff.domain.AssignmentRepository;
import com.pgmanagement.staff.domain.AssignmentType;
import com.pgmanagement.staff.domain.StaffMember;
import com.pgmanagement.staff.domain.StaffMemberRepository;
import com.pgmanagement.staff.domain.StaffRole;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Staff records and assignments. Assignments are recorded here as history. The Housekeeping and Work Order
 * services still do their own assignment, so this service does not yet enforce it across services.
 */
@Service
public class StaffService {

    private final StaffMemberRepository staff;
    private final AssignmentRepository assignments;
    private final MongoTemplate mongo;
    private final Clock clock;

    public StaffService(StaffMemberRepository staff, AssignmentRepository assignments, MongoTemplate mongo, Clock clock) {
        this.staff = staff;
        this.assignments = assignments;
        this.mongo = mongo;
        this.clock = clock;
    }

    @Transactional
    public StaffMember create(String userId, String employeeCode, String name, StaffRole role) {
        StaffMember member = StaffMember.create(userId, employeeCode, name, role, clock.instant());
        try {
            staff.insert(member);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "This user or employee code is already registered");
        }
        return member;
    }

    public StaffMember get(String id) {
        return staff.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Staff member not found"));
    }

    public PageResponse<StaffMember> list(StaffRole role, Boolean active, int page, int size) {
        Criteria criteria = new Criteria();
        if (role != null) {
            criteria = criteria.and("role").is(role);
        }
        if (active != null) {
            criteria = criteria.and("active").is(active);
        }
        long total = mongo.count(new Query(criteria), StaffMember.class);
        Query paged = new Query(criteria).with(PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name")));
        return PageResponse.of(mongo.find(paged, StaffMember.class), page, size, total);
    }

    @Transactional
    public StaffMember rename(String id, String name) {
        StaffMember member = get(id);
        member.rename(name, clock.instant());
        return staff.save(member);
    }

    @Transactional
    public StaffMember changeRole(String id, StaffRole role) {
        StaffMember member = get(id);
        if (member.getRole() != role && assignments.existsByStaffIdAndUnassignedAtIsNull(id)) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Unassign open work before changing this person's role");
        }
        member.changeRole(role, clock.instant());
        return staff.save(member);
    }

    /** Deactivating also closes every open assignment, so no work stays with someone who has left. */
    @Transactional
    public StaffMember deactivate(String id) {
        StaffMember member = get(id);
        Instant now = clock.instant();
        member.deactivate(now);
        List<Assignment> open = assignments.findByStaffIdAndUnassignedAtIsNull(id);
        open.forEach(a -> a.close(now));
        assignments.saveAll(open);
        return staff.save(member);
    }

    @Transactional
    public Assignment assign(String staffId, AssignmentType type, String refId, String actor) {
        StaffMember member = get(staffId);
        member.requireActive();
        if (!member.getRole().canTake(type)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "A " + member.getRole().name().toLowerCase().replace('_', ' ') + " cannot take a " + type.name().toLowerCase().replace('_', ' '));
        }
        Instant now = clock.instant();
        assignments.findFirstByRefIdAndUnassignedAtIsNull(refId).ifPresent(previous -> {
            previous.close(now);
            assignments.save(previous);
        });
        return assignments.save(Assignment.open(staffId, type, refId, actor, now));
    }

    @Transactional
    public Assignment unassign(String refId) {
        Assignment open = assignments.findFirstByRefIdAndUnassignedAtIsNull(refId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "No open assignment for this item"));
        open.close(clock.instant());
        return assignments.save(open);
    }

    public Page<Assignment> history(String staffId, int page, int size) {
        get(staffId);
        return assignments.findByStaffIdOrderByAssignedAtDesc(staffId, PageRequest.of(page, size));
    }
}
