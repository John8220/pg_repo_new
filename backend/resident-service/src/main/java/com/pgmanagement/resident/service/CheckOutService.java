package com.pgmanagement.resident.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.resident.client.RoomGateway;
import com.pgmanagement.resident.client.RoomRejectedException;
import com.pgmanagement.resident.client.RoomUnavailableException;
import com.pgmanagement.resident.domain.Resident;
import com.pgmanagement.resident.domain.ResidentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * Check-out: release the bed first, then record the check-out locally.
 *
 * If the local step fails, the resident stays CHECKED_IN and the bed is already free. A retry releases nothing
 * (the Room Service answers "not allocated") and completes the check-out. That makes the operation safe to repeat.
 */
@Service
public class CheckOutService {

    private static final Logger log = LoggerFactory.getLogger(CheckOutService.class);

    private final ResidentRepository residents;
    private final RoomGateway rooms;
    private final ResidentTransitions transitions;

    public CheckOutService(ResidentRepository residents, RoomGateway rooms, ResidentTransitions transitions) {
        this.residents = residents;
        this.rooms = rooms;
        this.transitions = transitions;
    }

    public Resident checkOut(String residentId, LocalDate requestedDate, String actor) {
        Resident resident = residents.findById(residentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Resident not found"));
        resident.requireCanCheckOut();

        LocalDate date = requestedDate != null ? requestedDate : LocalDate.now();
        if (date.isAfter(LocalDate.now())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "The check-out date cannot be in the future");
        }
        if (resident.getCheckInDate() != null && date.isBefore(resident.getCheckInDate())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "The check-out date cannot be before the check-in date");
        }

        String bedId = resident.getBedId();
        if (bedId != null) {
            releaseBed(bedId, residentId);
        } else {
            log.warn("Resident {} is checked in without a bed reference", residentId);
        }

        return transitions.completeCheckOut(residentId, date, actor);
    }

    private void releaseBed(String bedId, String residentId) {
        try {
            rooms.release(bedId, residentId);
        } catch (RoomRejectedException e) {
            if (e.getErrorCode() != ErrorCode.INVALID_STATE_TRANSITION) {
                throw new BusinessException(e.getErrorCode(), e.getMessage());
            }
            // The bed is already free for this resident, from an earlier attempt. Carry on.
        } catch (RoomUnavailableException e) {
            throw new BusinessException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "The room service is unavailable. The check-out was not recorded; please retry.");
        }
    }
}
