package com.pgmanagement.payment.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.YearMonth;

/** The two background jobs: monthly rent generation and overdue flagging. */
@Component
public class PaymentScheduler {

    private final RentService rent;
    private final PaymentService payments;
    private final Clock clock;

    public PaymentScheduler(RentService rent, PaymentService payments, Clock clock) {
        this.rent = rent;
        this.payments = payments;
        this.clock = clock;
    }

    /** Runs at 00:05 on the first of each month, in the property's time zone. */
    @Scheduled(cron = "0 5 0 1 * *", zone = "${pg.timezone:Asia/Kolkata}")
    public void generateCurrentMonth() {
        rent.generateMonth(YearMonth.now(clock));
    }

    /** Hourly, so an invoice is flagged within an hour of its due date. */
    @Scheduled(fixedDelayString = "${pg.payment.overdue-check-ms:3600000}")
    public void flagOverdue() {
        payments.markOverdue(clock.instant());
    }

}
