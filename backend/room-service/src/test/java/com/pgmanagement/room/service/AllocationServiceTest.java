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
import com.pgmanagement.room.domain.RoomType;
import com.pgmanagement.room.events.BedEvents;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AllocationServiceTest {

    private final BedRepository beds = mock(BedRepository.class);
    private final RoomRepository rooms = mock(RoomRepository.class);
    private final BedAllocationRepository allocations = mock(BedAllocationRepository.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final OutboxWriter outbox = mock(OutboxWriter.class);
    private final AllocationService service = new AllocationService(beds, rooms, allocations, mongo, outbox);

    private final Room activeRoom = room("room-1", true);

    @Test
    void allocatesAFreeBedAndWritesABedAllocatedEvent() {
        when(beds.findById("bed-1")).thenReturn(Optional.of(bed("bed-1", BedStatus.AVAILABLE, null)));
        when(rooms.findById("room-1")).thenReturn(Optional.of(activeRoom));
        when(allocations.findFirstByResidentIdAndStatus("res-1", AllocationStatus.ACTIVE)).thenReturn(Optional.empty());
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class))).thenReturn(modified(1));
        when(allocations.save(any(BedAllocation.class))).thenAnswer(inv -> inv.getArgument(0));

        AllocationService.AllocationResult result = service.allocate("bed-1", "res-1");

        assertThat(result.created()).isTrue();
        assertThat(result.allocation().getResidentId()).isEqualTo("res-1");
        assertThat(result.allocation().getStatus()).isEqualTo(AllocationStatus.ACTIVE);
        verify(outbox).write(eq(EventType.BED_ALLOCATED), eq("bed-1"), any(BedEvents.BedAllocated.class));
    }

    @Test
    void aBedTakenByAnotherResidentIsRefused() {
        // Read as AVAILABLE, but another request claimed it before our conditional write.
        when(beds.findById("bed-1")).thenReturn(
                Optional.of(bed("bed-1", BedStatus.AVAILABLE, null)),
                Optional.of(bed("bed-1", BedStatus.OCCUPIED, "res-2")));
        when(rooms.findById("room-1")).thenReturn(Optional.of(activeRoom));
        when(allocations.findFirstByResidentIdAndStatus("res-1", AllocationStatus.ACTIVE)).thenReturn(Optional.empty());
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class))).thenReturn(modified(0));

        assertError(() -> service.allocate("bed-1", "res-1"), ErrorCode.BED_ALREADY_ALLOCATED);
        verify(outbox, never()).write(any(), any(), any());
    }

    @Test
    void repeatingTheSameAllocationReturnsTheExistingOneWithoutAnotherEvent() {
        BedAllocation existing = new BedAllocation("bed-1", "room-1", "res-1", Instant.now());
        when(beds.findById("bed-1")).thenReturn(Optional.of(bed("bed-1", BedStatus.OCCUPIED, "res-1")));
        when(rooms.findById("room-1")).thenReturn(Optional.of(activeRoom));
        when(allocations.findFirstByResidentIdAndStatus("res-1", AllocationStatus.ACTIVE)).thenReturn(Optional.of(existing));

        AllocationService.AllocationResult result = service.allocate("bed-1", "res-1");

        assertThat(result.created()).isFalse();
        assertThat(result.allocation()).isSameAs(existing);
        verify(mongo, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class));
        verify(outbox, never()).write(any(), any(), any());
    }

    @Test
    void aResidentWhoAlreadyHasADifferentBedIsRefused() {
        BedAllocation elsewhere = new BedAllocation("bed-9", "room-1", "res-1", Instant.now());
        when(beds.findById("bed-1")).thenReturn(Optional.of(bed("bed-1", BedStatus.AVAILABLE, null)));
        when(rooms.findById("room-1")).thenReturn(Optional.of(activeRoom));
        when(allocations.findFirstByResidentIdAndStatus("res-1", AllocationStatus.ACTIVE)).thenReturn(Optional.of(elsewhere));

        assertError(() -> service.allocate("bed-1", "res-1"), ErrorCode.RESIDENT_ALREADY_HAS_BED);
    }

    @Test
    void aParallelAssignmentCaughtByTheIndexIsReportedAsAlreadyHasABed() {
        when(beds.findById("bed-1")).thenReturn(Optional.of(bed("bed-1", BedStatus.AVAILABLE, null)));
        when(rooms.findById("room-1")).thenReturn(Optional.of(activeRoom));
        when(allocations.findFirstByResidentIdAndStatus("res-1", AllocationStatus.ACTIVE)).thenReturn(Optional.empty());
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class)))
                .thenThrow(new org.springframework.dao.DuplicateKeyException("resident_one_bed"));

        assertError(() -> service.allocate("bed-1", "res-1"), ErrorCode.RESIDENT_ALREADY_HAS_BED);
    }

    @Test
    void inactiveRoomsCannotBeAllocated() {
        when(beds.findById("bed-1")).thenReturn(Optional.of(bed("bed-1", BedStatus.AVAILABLE, null)));
        when(rooms.findById("room-1")).thenReturn(Optional.of(room("room-1", false)));

        assertError(() -> service.allocate("bed-1", "res-1"), ErrorCode.INVALID_STATE_TRANSITION);
        verify(mongo, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class));
    }

    @Test
    void unknownBedIsNotFound() {
        when(beds.findById("missing")).thenReturn(Optional.empty());

        assertError(() -> service.allocate("missing", "res-1"), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void maintenanceBedCannotBeAllocated() {
        when(beds.findById("bed-1")).thenReturn(Optional.of(bed("bed-1", BedStatus.MAINTENANCE, null)));
        when(rooms.findById("room-1")).thenReturn(Optional.of(activeRoom));
        when(allocations.findFirstByResidentIdAndStatus("res-1", AllocationStatus.ACTIVE)).thenReturn(Optional.empty());
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class))).thenReturn(modified(0));

        assertError(() -> service.allocate("bed-1", "res-1"), ErrorCode.INVALID_STATE_TRANSITION);
    }

    @Test
    void releaseFreesTheBedAndWritesABedReleasedEvent() {
        BedAllocation active = new BedAllocation("bed-1", "room-1", "res-1", Instant.now());
        when(beds.existsById("bed-1")).thenReturn(true);
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class))).thenReturn(modified(1));
        when(allocations.findFirstByBedIdAndStatus("bed-1", AllocationStatus.ACTIVE)).thenReturn(Optional.of(active));
        when(allocations.save(any(BedAllocation.class))).thenAnswer(inv -> inv.getArgument(0));

        BedAllocation released = service.release("bed-1", "res-1");

        assertThat(released.getStatus()).isEqualTo(AllocationStatus.RELEASED);
        assertThat(released.getReleasedAt()).isNotNull();
        verify(outbox).write(eq(EventType.BED_RELEASED), eq("bed-1"), any(BedEvents.BedReleased.class));
    }

    @Test
    void releasingABedHeldByAnotherResidentIsRefused() {
        when(beds.existsById("bed-1")).thenReturn(true);
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class))).thenReturn(modified(0));

        assertError(() -> service.release("bed-1", "res-9"), ErrorCode.INVALID_STATE_TRANSITION);
        verify(outbox, never()).write(any(), any(), any());
    }

    @Test
    void bedCanBeSentToMaintenanceWhenAvailable() {
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class))).thenReturn(modified(1));
        when(beds.findById("bed-1")).thenReturn(Optional.of(bed("bed-1", BedStatus.MAINTENANCE, null)));

        Bed bed = service.changeStatus("bed-1", BedStatus.MAINTENANCE);

        assertThat(bed).isNotNull();
        verify(mongo).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class));
    }

    @Test
    void anOccupiedBedCannotGoToMaintenance() {
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class))).thenReturn(modified(0));
        when(beds.findById("bed-1")).thenReturn(Optional.of(bed("bed-1", BedStatus.OCCUPIED, "res-1")));

        assertError(() -> service.changeStatus("bed-1", BedStatus.MAINTENANCE), ErrorCode.INVALID_STATE_TRANSITION);
    }

    @Test
    void repeatingAStatusChangeIsHarmless() {
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class))).thenReturn(modified(0));
        when(beds.findById("bed-1")).thenReturn(Optional.of(bed("bed-1", BedStatus.MAINTENANCE, null)));

        Bed bed = service.changeStatus("bed-1", BedStatus.MAINTENANCE);

        assertThat(bed.getStatus()).isEqualTo(BedStatus.MAINTENANCE);
    }

    @Test
    void occupiedIsNeverSetDirectly() {
        assertError(() -> service.changeStatus("bed-1", BedStatus.OCCUPIED), ErrorCode.INVALID_STATE_TRANSITION);
        verify(mongo, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Bed.class));
    }

    private static void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
    }

    private static UpdateResult modified(long count) {
        return UpdateResult.acknowledged(count, count, null);
    }

    private static Bed bed(String id, BedStatus status, String residentId) {
        Bed bed = new Bed("room-1", "B01");
        ReflectionTestUtils.setField(bed, "id", id);
        ReflectionTestUtils.setField(bed, "status", status);
        ReflectionTestUtils.setField(bed, "currentResidentId", residentId);
        return bed;
    }

    private static Room room(String id, boolean active) {
        Room room = new Room("A101", "Room A101", 1, RoomType.DOUBLE, 2);
        ReflectionTestUtils.setField(room, "id", id);
        if (!active) {
            room.deactivate();
        }
        return room;
    }
}
