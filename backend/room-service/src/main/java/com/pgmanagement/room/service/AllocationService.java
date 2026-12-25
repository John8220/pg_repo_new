package com.pgmanagement.room.service;

import com.mongodb.client.result.UpdateResult;
import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.room.domain.AllocationStatus;
import com.pgmanagement.room.domain.Bed;
import com.pgmanagement.room.domain.BedAllocation;
import com.pgmanagement.room.domain.BedAllocationRepository;
import com.pgmanagement.room.domain.BedRepository;
import com.pgmanagement.room.domain.BedStatus;
import com.pgmanagement.room.domain.Room;
import com.pgmanagement.room.domain.RoomRepository;
import com.pgmanagement.room.events.BedEvents;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Bed allocation, release, and maintenance status.
 *
 * Safety comes from conditional updates. A bed moves to OCCUPIED only if it is AVAILABLE at the moment of
 * the write, and that check and the write are one atomic operation in MongoDB. Two requests for the same
 * bed cannot both succeed. The partial unique indexes in the database back this up.
 */
@Service
public class AllocationService {

    private final BedRepository beds;
    private final RoomRepository rooms;
    private final BedAllocationRepository allocations;
    private final MongoTemplate mongo;
    private final OutboxWriter outbox;

    public AllocationService(BedRepository beds, RoomRepository rooms, BedAllocationRepository allocations,
                             MongoTemplate mongo, OutboxWriter outbox) {
        this.beds = beds;
        this.rooms = rooms;
        this.allocations = allocations;
        this.mongo = mongo;
        this.outbox = outbox;
    }

    /**
     * @param created false when the resident already holds this bed (a repeated request), in which case the
     *                existing allocation is returned unchanged and no event is written
     */
    public record AllocationResult(BedAllocation allocation, boolean created) {
    }

    @Transactional
    public AllocationResult allocate(String bedId, String residentId) {
        Bed bed = findBed(bedId);
        Room room = rooms.findById(bed.getRoomId()).orElseThrow(() -> notFound("Room"));
        if (!room.isActive()) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "The room is inactive, so its beds cannot be allocated");
        }

        Optional<BedAllocation> existing = allocations.findFirstByResidentIdAndStatus(residentId, AllocationStatus.ACTIVE);
        if (existing.isPresent()) {
            if (existing.get().getBedId().equals(bedId)) {
                return new AllocationResult(existing.get(), false);
            }
            throw residentAlreadyHasBed();
        }

        Query claim = Query.query(Criteria.where("_id").is(bedId).and("status").is(BedStatus.AVAILABLE));
        Update occupy = new Update()
                .set("status", BedStatus.OCCUPIED)
                .set("currentResidentId", residentId);

        UpdateResult result;
        try {
            result = mongo.updateFirst(claim, occupy, Bed.class);
        } catch (DuplicateKeyException e) {
            // The partial unique index on currentResidentId: this resident was assigned a bed in a parallel request.
            throw residentAlreadyHasBed();
        }
        if (result.getModifiedCount() == 0) {
            return explainFailedClaim(bedId, residentId);
        }

        BedAllocation allocation = allocations.save(
                new BedAllocation(bedId, bed.getRoomId(), residentId, Instant.now()));
        outbox.write(EventType.BED_ALLOCATED, bedId, new BedEvents.BedAllocated(
                allocation.getId(), bedId, bed.getRoomId(), residentId, allocation.getAllocatedAt()));
        return new AllocationResult(allocation, true);
    }

    /**
     * Frees the bed only if it is currently occupied by this resident. Releasing someone else's bed is
     * refused, so a stale or mistaken request cannot free a bed that is in use.
     */
    @Transactional
    public BedAllocation release(String bedId, String residentId) {
        if (!beds.existsById(bedId)) {
            throw notFound("Bed");
        }
        Query release = Query.query(Criteria.where("_id").is(bedId)
                .and("status").is(BedStatus.OCCUPIED)
                .and("currentResidentId").is(residentId));
        Update free = new Update()
                .set("status", BedStatus.AVAILABLE)
                .unset("currentResidentId");

        UpdateResult result = mongo.updateFirst(release, free, Bed.class);
        if (result.getModifiedCount() == 0) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "This bed is not allocated to this resident");
        }

        BedAllocation allocation = allocations.findFirstByBedIdAndStatus(bedId, AllocationStatus.ACTIVE)
                .orElseThrow(() -> new IllegalStateException(
                        "Bed " + bedId + " was occupied but has no active allocation record"));
        Instant now = Instant.now();
        allocation.release(now);
        allocations.save(allocation);

        outbox.write(EventType.BED_RELEASED, bedId, new BedEvents.BedReleased(
                allocation.getId(), bedId, allocation.getRoomId(), residentId, now));
        return allocation;
    }

    /**
     * Moves a bed between AVAILABLE and MAINTENANCE. An occupied bed is never changed here; it must be released first.
     * Repeating the same change is harmless.
     */
    @Transactional
    public Bed changeStatus(String bedId, BedStatus target) {
        if (target == BedStatus.OCCUPIED) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "A bed becomes occupied only through allocation");
        }
        BedStatus from = target == BedStatus.MAINTENANCE ? BedStatus.AVAILABLE : BedStatus.MAINTENANCE;

        Query change = Query.query(Criteria.where("_id").is(bedId).and("status").is(from));
        UpdateResult result = mongo.updateFirst(change, new Update().set("status", target), Bed.class);

        Bed current = findBed(bedId);
        if (result.getModifiedCount() > 0 || current.getStatus() == target) {
            return current;
        }
        if (current.getStatus() == BedStatus.OCCUPIED) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "The bed is occupied. Release it before changing its status");
        }
        throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                "The bed cannot move from " + current.getStatus() + " to " + target);
    }

    public Bed getBed(String bedId) {
        return findBed(bedId);
    }

    public Optional<BedAllocation> activeAllocationFor(String residentId) {
        return allocations.findFirstByResidentIdAndStatus(residentId, AllocationStatus.ACTIVE);
    }

    /** The claim failed. Read the bed again to find out why. */
    private AllocationResult explainFailedClaim(String bedId, String residentId) {
        Bed current = findBed(bedId);
        if (current.getStatus() == BedStatus.OCCUPIED && residentId.equals(current.getCurrentResidentId())) {
            // A parallel request for the same resident and bed already succeeded. Return its allocation.
            BedAllocation active = allocations.findFirstByBedIdAndStatus(bedId, AllocationStatus.ACTIVE)
                    .orElseThrow(() -> new IllegalStateException(
                            "Bed " + bedId + " is occupied by this resident but has no active allocation record"));
            return new AllocationResult(active, false);
        }
        if (current.getStatus() == BedStatus.OCCUPIED) {
            throw new BusinessException(ErrorCode.BED_ALREADY_ALLOCATED, "The bed is already occupied");
        }
        if (current.getStatus() == BedStatus.MAINTENANCE) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "The bed is under maintenance");
        }
        throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION,
                "The bed changed while it was being allocated. Please retry");
    }

    private Bed findBed(String bedId) {
        return beds.findById(bedId).orElseThrow(() -> notFound("Bed"));
    }

    private static BusinessException notFound(String what) {
        return new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, what + " not found");
    }

    private static BusinessException residentAlreadyHasBed() {
        return new BusinessException(ErrorCode.RESIDENT_ALREADY_HAS_BED, "This resident already has a bed");
    }
}
