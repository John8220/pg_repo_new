package com.pgmanagement.payment.events;

import java.time.Instant;

/**
 * Payloads this service publishes. Consumers depend on these field names, so a change needs a new eventVersion.
 * Amounts are in paise.
 */
public final class PaymentEvents {

    private PaymentEvents() {
    }

    /** EventType.RENT_GENERATED. Notification sends the resident a reminder. */
    public record RentGenerated(String invoiceId, String residentId, String billingMonth,
                                long amountDueMinor, Instant dueDate) {
    }

    /** EventType.PAYMENT_COMPLETED, published once per payment recorded. */
    public record PaymentCompleted(String paymentId, String invoiceId, String residentId,
                                   long amountMinor, String invoiceStatus) {
    }

    /** EventType.PAYMENT_OVERDUE, published once when an invoice first becomes overdue. */
    public record PaymentOverdue(String invoiceId, String residentId, String billingMonth,
                                 long balanceMinor, Instant dueDate) {
    }
}
