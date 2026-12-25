package com.pgmanagement.resident.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.resident.client.AllocationReply;
import com.pgmanagement.resident.client.RoomGateway;
import com.pgmanagement.resident.client.RoomRejectedException;
import com.pgmanagement.resident.client.RoomUnavailableException;
import com.pgmanagement.resident.domain.Resident;
import com.pgmanagement.resident.domain.ResidentRepository;
import com.pgmanagement.resident.domain.SagaInstance;
import com.pgmanagement.resident.domain.SagaInstance.Status;
import com.pgmanagement.resident.domain.SagaInstance.Type;
import com.pgmanagement.resident.domain.SagaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * Assign-and-check-in saga, orchestrated here (ADR 0004).
 *
 *   1. Allocate the bed in the Room Service.
 *   2. Record the check-in locally in one transaction.
 *   3. If step 2 fails, release the bed (compensation).
 *
 * The saga is not run in a single outer transaction, since one spans two services. Each step commits on its own
 * and the saga row records progress.
 */
@Service
public class CheckInService {

    private static final Logger log = LoggerFactory.getLogger(CheckInService.class);

    private final ResidentRepository residents;
    private final SagaRepository sagas;
    private final RoomGateway rooms;
    private final ResidentTransitions transitions;

    public CheckInService(ResidentRepository residents, SagaRepository sagas,
                          RoomGateway rooms, ResidentTransitions transitions) {
        this.residents = residents;
        this.sagas = sagas;
        this.rooms = rooms;
        this.transitions = transitions;
    }

    public Resident checkIn(String residentId, String bedId, LocalDate requestedDate, String actor) {
        Resident resident = residents.findById(residentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Resident not found"));
        resident.requireCanCheckIn();

        if (sagas.existsByResidentIdAndStatus(residentId, Status.RUNNING)) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "A check-in is already in progress for this resident");
        }
        LocalDate date = requestedDate != null ? requestedDate : LocalDate.now();
        if (date.isAfter(LocalDate.now())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "The check-in date cannot be in the future");
        }

        SagaInstance saga = sagas.save(new SagaInstance(Type.ASSIGN_AND_CHECK_IN, residentId, bedId));

        AllocationReply allocation;
        try {
            allocation = rooms.allocate(bedId, residentId);
        } catch (RoomRejectedException e) {
            // Refused by the Room Service. Nothing was allocated, so there is nothing to undo.
            saga.failed(e.getMessage());
            sagas.save(saga);
            throw new BusinessException(e.getErrorCode(), e.getMessage());
        } catch (RoomUnavailableException e) {
            // The outcome is unknown: the bed may have been allocated before the failure. Try to undo it.
            log.warn("Allocation outcome unknown for saga {}", saga.getId());
            undo(saga, residentId, bedId, "Room service unavailable during allocation");
            throw new BusinessException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "The room service is unavailable. Please retry the check-in.");
        }

        saga.bedAllocated(allocation.roomId(), allocation.allocationId());
        sagas.save(saga);

        try {
            return transitions.completeCheckIn(residentId, saga.getId(), allocation.roomId(), bedId,
                    allocation.allocationId(), date, actor);
        } catch (RuntimeException e) {
            // The local commit failed, so the resident is still REGISTERED. Release the bed so it is not stranded.
            undo(saga, residentId, bedId, "Local check-in failed: " + e.getMessage());
            throw e;
        }
    }

    /**
     * Compensation. Releasing a bed the resident does not hold is treated as already undone. If the release
     * itself fails, the saga is marked FAILED so the bed can be found and freed by hand.
     */
    void undo(SagaInstance saga, String residentId, String bedId, String reason) {
        try {
            rooms.release(bedId, residentId);
            saga.compensated(reason);
        } catch (RoomRejectedException e) {
            saga.compensated(reason);
        } catch (RuntimeException e) {
            log.error("Could not release bed {} for saga {}; manual release needed", bedId, saga.getId(), e);
            saga.failed("Could not undo the bed allocation: " + reason);
        }
        sagas.save(saga);
    }
}
