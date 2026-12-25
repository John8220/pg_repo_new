package com.pgmanagement.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Rent plans, monthly invoices, partial payments and receipts. Owns payment_db.
 * Money is stored as whole paise (minor units), never as floating point.
 */
@SpringBootApplication(scanBasePackages = {"com.pgmanagement.payment", "com.pgmanagement.common"})
@EnableScheduling
public class PaymentServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaymentServiceApplication.class, args);
    }

    /** The business clock. Billing months and due dates are computed in the property's time zone. */
    @Bean
    Clock businessClock(@Value("${pg.timezone:Asia/Kolkata}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
