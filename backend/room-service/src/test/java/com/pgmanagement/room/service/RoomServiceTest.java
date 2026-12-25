package com.pgmanagement.room.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.room.domain.Bed;
import com.pgmanagement.room.domain.BedRepository;
import com.pgmanagement.room.domain.BedStatus;
import com.pgmanagement.room.domain.Room;
import com.pgmanagement.room.domain.RoomRepository;
import com.pgmanagement.room.domain.RoomType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RoomServiceTest {

    private final RoomRepository rooms = mock(RoomRepository.class);
    private final BedRepository beds = mock(BedRepository.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final RoomService service = new RoomService(rooms, beds, mongo);

    @Test
    @SuppressWarnings("unchecked")
    void createStoresUpperCaseCodeAndOneBedPerCapacityNumberedWithPadding() {
        when(rooms.existsByCode("A101")).thenReturn(false);
        when(rooms.save(any(Room.class))).thenAnswer(inv -> {
            Room room = inv.getArgument(0);
            ReflectionTestUtils.setField(room, "id", "room-1");
            return room;
        });

        Room room = service.create(" a101 ", "Room A101", 1, RoomType.DORM, 3);

        assertThat(room.getCode()).isEqualTo("A101");
        ArgumentCaptor<List<Bed>> captor = (ArgumentCaptor) ArgumentCaptor.forClass(List.class);
        verify(beds).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(Bed::getBedNumber).containsExactly("B01", "B02", "B03");
        assertThat(captor.getValue()).extracting(Bed::getRoomId).containsOnly("room-1");
    }

    @Test
    void duplicateRoomCodeIsRejected() {
        when(rooms.existsByCode("A101")).thenReturn(true);

        assertThatThrownBy(() -> service.create("A101", "Dup", 1, RoomType.SINGLE, 1))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_RESOURCE));
        verify(beds, never()).saveAll(any());
    }

    @Test
    void capacityOutsideTheAllowedRangeIsRejected() {
        assertThatThrownBy(() -> service.create("A101", "Too big", 1, RoomType.DORM, RoomService.MAX_CAPACITY + 1))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(rooms, never()).save(any());
    }

    @Test
    void aRoomWithOccupiedBedsCannotBeDeactivated() {
        Room room = room("room-1");
        when(rooms.findById("room-1")).thenReturn(Optional.of(room));
        when(beds.countByRoomIdAndStatus("room-1", BedStatus.OCCUPIED)).thenReturn(2L);

        assertThatThrownBy(() -> service.deactivate("room-1"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
        assertThat(room.isActive()).isTrue();
    }

    @Test
    void anEmptyRoomIsDeactivated() {
        Room room = room("room-1");
        when(rooms.findById("room-1")).thenReturn(Optional.of(room));
        when(beds.countByRoomIdAndStatus("room-1", BedStatus.OCCUPIED)).thenReturn(0L);

        service.deactivate("room-1");

        assertThat(room.isActive()).isFalse();
        verify(rooms).save(room);
    }

    @Test
    void occupancyCountsEachBedStatus() {
        when(rooms.findById("room-1")).thenReturn(Optional.of(room("room-1")));
        when(beds.countByRoomIdAndStatus("room-1", BedStatus.OCCUPIED)).thenReturn(1L);
        when(beds.countByRoomIdAndStatus("room-1", BedStatus.AVAILABLE)).thenReturn(1L);
        when(beds.countByRoomIdAndStatus("room-1", BedStatus.MAINTENANCE)).thenReturn(0L);

        RoomService.Occupancy occupancy = service.occupancy("room-1");

        assertThat(occupancy.capacity()).isEqualTo(2);
        assertThat(occupancy.occupied()).isEqualTo(1);
        assertThat(occupancy.available()).isEqualTo(1);
        assertThat(occupancy.maintenance()).isZero();
    }

    @Test
    void unknownRoomIsNotFound() {
        when(rooms.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get("missing"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
    }

    @Test
    void bedNumbersArePaddedSoTheySortCorrectly() {
        assertThat(RoomService.bedNumber(1)).isEqualTo("B01");
        assertThat(RoomService.bedNumber(10)).isEqualTo("B10");
    }

    private static Room room(String id) {
        Room room = new Room("A101", "Room A101", 1, RoomType.DOUBLE, 2);
        ReflectionTestUtils.setField(room, "id", id);
        return room;
    }
}
