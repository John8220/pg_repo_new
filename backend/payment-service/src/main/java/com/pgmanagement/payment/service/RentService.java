package com.pgmanagement.payment.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.payment.billing.RentCalculator;
import com.pgmanagement.payment.domain.RentInvoice;
import com.pgmanagement.payment.domain.RentPlan;
import com.pgmanagement.payment.domain.RentInvoiceRepository;
import com.pgmanagement.payment.domain.RentPlanRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;

/** Rent plans and rent generation. Check-in and check-out events reach here through the Kafka listener. */
@Service
public class RentService {

    private static final Logger log = LoggerFactory.getLogger(RentService.class);

    public record Generation(String month, int generated, int skipped, int failed) {
    }

    private final RentPlanRepository plans;
    private final RentInvoiceRepository invoices;
    private final RentIssuer issuer;
    private final Clock clock;

    public RentService(RentPlanRepository plans, RentInvoiceRepository invoices, RentIssuer issuer, Clock clock) {
        this.plans = plans;
        this.invoices = invoices;
        this.issuer = issuer;
        this.clock = clock;
    }

    @Transactional
    public RentPlan setMonthlyRent(String residentId, long monthlyRentMinor) {
        if (monthlyRentMinor <= 0) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "The monthly rent must be positive");
        }
        RentPlan plan = plans.findByResidentId(residentId)
                .orElseGet(() -> new RentPlan(residentId, monthlyRentMinor, clock.instant()));
        plan.setMonthlyRent(monthlyRentMinor, clock.instant());
        return plans.save(plan);
    }

    public RentPlan plan(String residentId) {
        return plans.findByResidentId(residentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "No rent plan for this resident"));
    }

    /**
     * Starts the stay and issues the check-in month's invoice (prorated from the check-in date). Runs inside the
     * consumer's transaction, so a redelivered event is skipped before it gets here.
     */
    @Transactional
    public void onCheckedIn(String residentId, LocalDate checkInDate) {
        plans.findByResidentId(residentId).ifPresentOrElse(plan -> {
            plan.startStay(checkInDate, clock.instant());
            plans.save(plan);
            issuer.issue(plan, YearMonth.from(checkInDate));
        }, () -> log.warn("Resident {} checked in but has no rent plan; no invoice issued", residentId));
    }

    /**
     * Ends the stay. If the checkout month's invoice already exists at the full amount, it is reduced to the
     * prorated amount. Money already paid is never reduced.
     */
    @Transactional
    public void onCheckedOut(String residentId, LocalDate checkOutDate) {
        plans.findByResidentId(residentId).ifPresentOrElse(plan -> {
            if (plan.start() == null) {
                log.warn("Resident {} checked out without a recorded check-in; nothing to adjust", residentId);
                return;
            }
            plan.endStay(checkOutDate, clock.instant());
            plans.save(plan);
            YearMonth month = YearMonth.from(checkOutDate);
            invoices.findByResidentIdAndBillingMonth(residentId, month.toString()).ifPresent(invoice -> {
                long prorated = RentCalculator.amountFor(plan.getMonthlyRentMinor(), plan.start(), plan.end(), month);
                invoice.adjustDue(prorated);
                invoices.save(invoice);
            });
        }, () -> log.warn("Resident {} checked out but has no rent plan", residentId));
    }

    /**
     * Issues the month's invoices for every plan that covers it. Safe to run again: plans that already have an
     * invoice are counted as skipped. Each resident is its own transaction, so one failure does not stop the rest.
     */
    public Generation generateMonth(YearMonth month) {
        int generated = 0;
        int skipped = 0;
        int failed = 0;
        for (RentPlan plan : plans.findAll()) {
            if (!plan.overlaps(month)) {
                continue;
            }
            try {
                if (issuer.issue(plan, month)) {
                    generated++;
                } else {
                    skipped++;
                }
            } catch (RuntimeException e) {
                failed++;
                log.error("Could not issue rent for resident {} in {}", plan.getResidentId(), month, e);
            }
        }
        return new Generation(month.toString(), generated, skipped, failed);
    }
}
