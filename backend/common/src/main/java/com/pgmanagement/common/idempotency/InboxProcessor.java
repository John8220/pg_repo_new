package com.pgmanagement.common.idempotency;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs a consumer's side effects at most once per event.
 *
 * The check, the side effects and the "processed" record share one MongoDB transaction, so either all of them
 * commit or none do. A redelivered event finds its record and is skipped.
 *
 * Call this from a @KafkaListener. The consumer name is part of the key, so two consumers in one service can both
 * handle the same event. If two deliveries race, one transaction fails on the unique _id and the listener retries;
 * on the retry the record exists and the event is skipped.
 */
@Component
public class InboxProcessor {

    private final ProcessedEventRepository processed;

    public InboxProcessor(ProcessedEventRepository processed) {
        this.processed = processed;
    }

    /** @return true if the side effects ran, false if the event had already been handled */
    @Transactional
    public boolean handleOnce(String consumer, String eventId, Runnable sideEffects) {
        String key = key(consumer, eventId);
        if (processed.existsById(key)) {
            return false;
        }
        sideEffects.run();
        processed.insert(new ProcessedEvent(key));
        return true;
    }

    static String key(String consumer, String eventId) {
        return consumer + ":" + eventId;
    }
}
