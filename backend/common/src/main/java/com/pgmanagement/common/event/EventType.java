package com.pgmanagement.common.event;

import java.util.List;

/**
 * Catalogue of every Kafka event in the system. Each event has a stable wire name (used as
 * eventType in the envelope) and the topic it is published to.
 *
 * Topics are per aggregate so that events for one aggregate stay ordered (message key = aggregateId).
 */
public enum EventType {

    RESIDENT_CHECKED_IN("ResidentCheckedIn", Topics.RESIDENT),
    RESIDENT_CHECKED_OUT("ResidentCheckedOut", Topics.RESIDENT),
    BED_ALLOCATED("BedAllocated", Topics.ROOM),
    BED_RELEASED("BedReleased", Topics.ROOM),
    RENT_GENERATED("RentGenerated", Topics.PAYMENT),
    PAYMENT_COMPLETED("PaymentCompleted", Topics.PAYMENT),
    PAYMENT_OVERDUE("PaymentOverdue", Topics.PAYMENT),
    HOUSEKEEPING_TASK_CREATED("HousekeepingTaskCreated", Topics.HOUSEKEEPING),
    WORK_ORDER_CREATED("WorkOrderCreated", Topics.WORK_ORDER),
    WORK_ORDER_COMPLETED("WorkOrderCompleted", Topics.WORK_ORDER);

    private final String wireName;
    private final String topic;

    EventType(String wireName, String topic) {
        this.wireName = wireName;
        this.topic = topic;
    }

    /** Name written into the envelope's eventType field, for example "ResidentCheckedIn". */
    public String wireName() {
        return wireName;
    }

    public String topic() {
        return topic;
    }

    /** Topic name constants. Kept in one place so producers and consumers cannot drift apart. */
    public static final class Topics {
        public static final String RESIDENT = "resident.events";
        public static final String ROOM = "room.events";
        public static final String PAYMENT = "payment.events";
        public static final String HOUSEKEEPING = "housekeeping.events";
        public static final String WORK_ORDER = "workorder.events";

        /** Every topic in use. Used to declare topics at startup. */
        public static final List<String> ALL = List.of(RESIDENT, ROOM, PAYMENT, HOUSEKEEPING, WORK_ORDER);

        /** Suffix of the dead-letter topic that receives messages a consumer could not process. */
        public static final String DLT_SUFFIX = ".DLT";

        private Topics() {
        }

        public static String deadLetterOf(String topic) {
            return topic + DLT_SUFFIX;
        }
    }
}
