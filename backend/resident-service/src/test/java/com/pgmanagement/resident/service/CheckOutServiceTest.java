package com.pgmanagement.resident.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.resident.client.AllocationReply;
import com.pgmanagement.resident.client.RoomGateway;
import com.pgmanagement.resident.client.RoomRejectedException;
import com.pgmanagement.resident.client.RoomUnavailableException;
import com.pgmanagement.resident.domain.IdProofType;
import com.pgmanagement.resident.domain.Resident;
import com.pgmanagement.resident.domain.ResidentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CheckOutServiceTest {

    private ResidentRepository residents;
    private RoomGateway rooms;
    private ResidentTransitions transitions;
    private CheckOutService service;
    private Resident resident;

    @BeforeEach
    void setUp() {
        residents = mock(ResidentRepository.class);
        rooms = mock(RoomGateway.class);
        transitions = mock(ResidentTransitions.class);
        service = new CheckOutService(residents, rooms, transitions);

        resident = new Resident("Asha", "Rao", "+91 98450 00000", null,
                IdProofType.AADHAAR, "XXXXXXXX1234", null, null);
        resident.checkIn("room-1", "bed-1", LocalDate.now().minusDays(10));
        when(residents.findById("res-1")).thenReturn(Optional.of(resident));
        when(transitions.completeCheckOut(anyString(), any(LocalDate.class), anyString())).thenReturn(resident);
    }

    @Test
    void releasesTheBedBeforeRecordingTheCheckOut() {
        when(rooms.release("bed-1", "res-1")).thenReturn(
                new AllocationReply("alloc-1", "bed-1", "room-1", "res-1", "RELEASED", Instant.now(), Instant.now()));

        service.checkOut("res-1", null, "manager-1");

        InOrder order = inOrder(rooms, transitions);
        order.verify(rooms).release("bed-1", "res-1");
        order.verify(transitions).completeCheckOut(eq("res-1"), any(LocalDate.class), eq("manager-1"));
    }

    @Test
    void alreadyReleasedBedStillCompletesTheCheckOut() {
        when(rooms.release("bed-1", "res-1"))
                .thenThrow(new RoomRejectedException(ErrorCode.INVALID_STATE_TRANSITION, "not held"));

        service.checkOut("res-1", null, "manager-1");

        verify(transitions).completeCheckOut(anyString(), any(LocalDate.class), anyString());
    }

    @Test
    void otherRefusalFromRoomStopsTheCheckOut() {
        when(rooms.release("bed-1", "res-1"))
                .thenThrow(new RoomRejectedException(ErrorCode.RESOURCE_NOT_FOUND, "no bed"));

        assertThatThrownBy(() -> service.checkOut("res-1", null, "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
        verify(transitions, never()).completeCheckOut(anyString(), any(LocalDate.class), anyString());
    }

    @Test
    void unreachableRoomLeavesTheResidentCheckedIn() {
        when(rooms.release("bed-1", "res-1")).thenThrow(new RoomUnavailableException("down", null));

        assertThatThrownBy(() -> service.checkOut("res-1", null, "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(transitions, never()).completeCheckOut(anyString(), any(LocalDate.class), anyString());
    }

    @Test
    void residentWhoIsNotCheckedInIsRefusedBeforeAnyRoomCall() {
        Resident registered = new Resident("Ravi", "Kumar", "+91 90000 11111", null,
                IdProofType.PASSPORT, "XXXX1234", null, null);
        when(residents.findById("res-2")).thenReturn(Optional.of(registered));

        assertThatThrownBy(() -> service.checkOut("res-2", null, "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
        verifyNoInteractions(rooms);
    }

    @Test
    void checkOutDateBeforeCheckInIsRefused() {
        assertThatThrownBy(() -> service.checkOut("res-1", LocalDate.now().minusDays(20), "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verifyNoInteractions(rooms);
    }
}
