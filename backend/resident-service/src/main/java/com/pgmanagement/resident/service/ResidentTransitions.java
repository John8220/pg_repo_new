package com.pgmanagement.resident.service;

import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.resident.domain.Resident;
import com.pgmanagement.resident.domain.ResidentHistory;
import com.pgmanagement.resident.domain.ResidentHistoryRepository;
import com.pgmanagement.resident.domain.ResidentRepository;
import com.pgmanagement.resident.domain.SagaInstance;
import com.pgmanagement.resident.domain.SagaRepository;
import com.pgmanagement.resident.events.ResidentEvents;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

/**
 * The local, database-only steps of the workflows. Each method is one transaction: the resident's state,
 * the history line, the saga status, and the outbox event either all commit or none do.
 * Bed changes happen in the Room Service and are not part of this transaction.
 */
@Service
public class ResidentTransitions {

    private final ResidentRepository residents;
    private final ResidentHistoryRepository history;
    private final SagaRepository sagas;
    private final OutboxWriter outbox;

    public ResidentTransitions(ResidentRepository residents, ResidentHistoryRepository history,
                               SagaRepository sagas, OutboxWriter outbox) {
        this.residents = residents;
        this.history = history;
        this.sagas = sagas;
        this.outbox = outbox;
    }

    @Transactional
    public Resident completeCheckIn(String residentId, String sagaId, String roomId, String bedId,
                                    String allocationId, LocalDate date, String actor) {
        Resident resident = load(residentId);
        resident.checkIn(roomId, bedId, date);
        residents.save(resident);

        history.save(new ResidentHistory(residentId, "CHECKED_IN", Instant.now(), actor, "Bed " + bedId));

        SagaInstance saga = sagas.findById(sagaId)
                .orElseThrow(() -> new IllegalStateException("Saga " + sagaId + " not found"));
        saga.complete();
        sagas.save(saga);

        outbox.write(EventType.RESIDENT_CHECKED_IN, residentId, new ResidentEvents.ResidentCheckedIn(
                residentId, resident.getFullName(), roomId, bedId, allocationId, date));
        return resident;
    }

    @Transactional
    public Resident completeCheckOut(String residentId, LocalDate date, String actor) {
        Resident resident = load(residentId);
        String roomId = resident.getRoomId();
        String bedId = resident.getBedId();
        resident.checkOut(date);
        residents.save(resident);

        history.save(new ResidentHistory(residentId, "CHECKED_OUT", Instant.now(), actor, "Bed " + bedId));

        outbox.write(EventType.RESIDENT_CHECKED_OUT, residentId,
                new ResidentEvents.ResidentCheckedOut(residentId, roomId, bedId, date));
        return resident;
    }

    private Resident load(String residentId) {
        return residents.findById(residentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Resident not found"));
    }
}
