package com.pgmanagement.payment.service;

import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.payment.billing.RentCalculator;
import com.pgmanagement.payment.domain.RentInvoice;
import com.pgmanagement.payment.domain.RentPlan;
import com.pgmanagement.payment.domain.RentInvoiceRepository;
import com.pgmanagement.payment.events.PaymentEvents;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;

/**
 * Issues one invoice for one plan and month: the invoice and its RentGenerated event commit together.
 *
 * Duplicate prevention: an invoice is issued only if none exists for that resident and month. The unique index
 * "resident_month_unique" backs this up if two runs race. A duplicate there throws, which rolls back this
 * transaction, so nothing is issued twice.
 *
 * This is a separate bean so that each issue is its own transaction. One failing resident does not roll back the
 * month's other invoices.
 */
@Component
public class RentIssuer {

    private final RentInvoiceRepository invoices;
    private final OutboxWriter outbox;
    private final Clock clock;

    public RentIssuer(RentInvoiceRepository invoices, OutboxWriter outbox, Clock clock) {
        this.invoices = invoices;
        this.outbox = outbox;
        this.clock = clock;
    }

    /** @return true if an invoice was issued, false if the plan does not charge that month or one already exists */
    @Transactional
    public boolean issue(RentPlan plan, YearMonth month) {
        if (!plan.overlaps(month)) {
            return false;
        }
        String residentId = plan.getResidentId();
        String billingMonth = month.toString();
        if (invoices.existsByResidentIdAndBillingMonth(residentId, billingMonth)) {
            return false;
        }
        long amount = RentCalculator.amountFor(plan.getMonthlyRentMinor(), plan.start(), plan.end(), month);
        if (amount == 0) {
            return false;
        }
        Instant dueDate = RentCalculator.dueDate(month, plan.start(), clock.getZone());
        RentInvoice invoice = RentInvoice.issue(residentId, month, amount, dueDate,
                "Rent for " + billingMonth, clock.instant());
        invoices.insert(invoice);
        outbox.write(EventType.RENT_GENERATED, residentId, new PaymentEvents.RentGenerated(
                invoice.getId(), residentId, billingMonth, amount, dueDate));
        return true;
    }
}
