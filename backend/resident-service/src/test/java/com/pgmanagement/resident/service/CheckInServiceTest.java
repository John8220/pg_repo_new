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
import com.pgmanagement.resident.domain.SagaInstance;
import com.pgmanagement.resident.domain.SagaInstance.Status;
import com.pgmanagement.resident.domain.SagaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CheckInServiceTest {

    private ResidentRepository residents;
    private SagaRepository sagas;
    private RoomGateway rooms;
    private ResidentTransitions transitions;
    private CheckInService service;
    private Resident resident;

    @BeforeEach
    void setUp() {
        residents = mock(ResidentRepository.class);
        sagas = mock(SagaRepository.class);
        rooms = mock(RoomGateway.class);
        transitions = mock(ResidentTransitions.class);
        service = new CheckInService(residents, sagas, rooms, transitions);

        resident = new Resident("Asha", "Rao", "+91 98450 00000", null,
                IdProofType.AADHAAR, "XXXXXXXX1234", null, null);
        when(residents.findById("res-1")).thenReturn(Optional.of(resident));
        when(sagas.save(any(SagaInstance.class))).thenAnswer(i -> i.getArgument(0));
    }

    private AllocationReply reply() {
        return new AllocationReply("alloc-1", "bed-1", "room-1", "res-1", "ALLOCATED", Instant.now(), null);
    }

    private SagaInstance lastSavedSaga() {
        ArgumentCaptor<SagaInstance> captor = ArgumentCaptor.forClass(SagaInstance.class);
        verify(sagas, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void allocatesThenRecordsTheCheckIn() {
        when(rooms.allocate("bed-1", "res-1")).thenReturn(reply());
        // The saga ID is null in this test (the mock repository assigns none), so match it with any().
        when(transitions.completeCheckIn(eq("res-1"), any(), eq("room-1"), eq("bed-1"),
                eq("alloc-1"), any(LocalDate.class), eq("manager-1"))).thenReturn(resident);

        Resident result = service.checkIn("res-1", "bed-1", LocalDate.now(), "manager-1");

        assertThat(result).isSameAs(resident);
        verify(rooms, never()).release(anyString(), anyString());
    }

    @Test
    void notRegisteredResidentIsRefusedBeforeAnyRoomCall() {
        resident.checkIn("room-9", "bed-9", LocalDate.now());

        assertThatThrownBy(() -> service.checkIn("res-1", "bed-1", LocalDate.now(), "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
        org.mockito.Mockito.verifyNoInteractions(rooms);
    }

    @Test
    void checkInAlreadyRunningIsRefused() {
        when(sagas.existsByResidentIdAndStatus("res-1", Status.RUNNING)).thenReturn(true);

        assertThatThrownBy(() -> service.checkIn("res-1", "bed-1", LocalDate.now(), "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
        org.mockito.Mockito.verifyNoInteractions(rooms);
    }

    @Test
    void futureCheckInDateIsRefused() {
        assertThatThrownBy(() -> service.checkIn("res-1", "bed-1", LocalDate.now().plusDays(3), "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        org.mockito.Mockito.verifyNoInteractions(rooms);
    }

    @Test
    void refusedAllocationFailsTheSagaWithoutReleasing() {
        when(rooms.allocate("bed-1", "res-1"))
                .thenThrow(new RoomRejectedException(ErrorCode.BED_ALREADY_ALLOCATED, "taken"));

        assertThatThrownBy(() -> service.checkIn("res-1", "bed-1", LocalDate.now(), "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.BED_ALREADY_ALLOCATED));

        assertThat(lastSavedSaga().getStatus()).isEqualTo(Status.FAILED);
        verify(rooms, never()).release(anyString(), anyString());
    }

    @Test
    void unreachableRoomServiceTriggersReleaseAndReportsUnavailable() {
        when(rooms.allocate("bed-1", "res-1")).thenThrow(new RoomUnavailableException("timeout", null));

        assertThatThrownBy(() -> service.checkIn("res-1", "bed-1", LocalDate.now(), "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));

        verify(rooms).release("bed-1", "res-1");
        assertThat(lastSavedSaga().getStatus()).isEqualTo(Status.COMPENSATED);
    }

    @Test
    void failedReleaseLeavesSagaFailedForManualFollowUp() {
        when(rooms.allocate("bed-1", "res-1")).thenThrow(new RoomUnavailableException("timeout", null));
        when(rooms.release("bed-1", "res-1")).thenThrow(new RoomUnavailableException("still down", null));

        assertThatThrownBy(() -> service.checkIn("res-1", "bed-1", LocalDate.now(), "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));

        SagaInstance saga = lastSavedSaga();
        assertThat(saga.getStatus()).isEqualTo(Status.FAILED);
        assertThat(saga.getLastError()).contains("Could not undo");
    }

    @Test
    void localCommitFailureReleasesTheBedAndRethrows() {
        when(rooms.allocate("bed-1", "res-1")).thenReturn(reply());
        when(transitions.completeCheckIn(anyString(), any(), anyString(), anyString(), anyString(),
                any(LocalDate.class), anyString()))
                .thenThrow(new IllegalStateException("write conflict"));

        assertThatThrownBy(() -> service.checkIn("res-1", "bed-1", LocalDate.now(), "m"))
                .isInstanceOf(IllegalStateException.class);

        verify(rooms).release("bed-1", "res-1");
        assertThat(lastSavedSaga().getStatus()).isEqualTo(Status.COMPENSATED);
    }
}
