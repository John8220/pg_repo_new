package com.pgmanagement.resident.service;

import com.pgmanagement.resident.domain.SagaInstance;
import com.pgmanagement.resident.domain.SagaInstance.Status;
import com.pgmanagement.resident.domain.SagaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Finds check-in sagas that were left RUNNING, which happens when the process dies mid-saga.
 *
 * It marks them FAILED and logs the bed, so someone can release it. It does not release the bed itself: the
 * caller's token expired long ago, and the Room Service has no service-to-service credential yet.
 * The follow-up is a service identity for background work.
 */
@Component
public class SagaSweeper {

    static final Duration STALE_AFTER = Duration.ofMinutes(5);

    private static final Logger log = LoggerFactory.getLogger(SagaSweeper.class);

    private final SagaRepository sagas;

    public SagaSweeper(SagaRepository sagas) {
        this.sagas = sagas;
    }

    @Scheduled(fixedDelay = 60_000)
    public void runScheduled() {
        sweep();
    }

    /** Returns how many abandoned sagas were marked. */
    public int sweep() {
        List<SagaInstance> stale = sagas.findByStatusAndUpdatedAtBefore(Status.RUNNING, Instant.now().minus(STALE_AFTER));
        for (SagaInstance saga : stale) {
            saga.failed("Abandoned before completion. Check bed " + saga.getBedId() + " in the room service.");
            sagas.save(saga);
            log.warn("Abandoned check-in saga {} for resident {}; bed {} may need a manual release",
                    saga.getId(), saga.getResidentId(), saga.getBedId());
        }
        return stale.size();
    }
}
