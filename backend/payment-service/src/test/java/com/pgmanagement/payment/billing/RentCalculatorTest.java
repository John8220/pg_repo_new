package com.pgmanagement.payment.billing;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RentCalculatorTest {

    private static final YearMonth DEC = YearMonth.of(2026, 12);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Test
    void prorationRoundsHalfUpToThePaisa() {
        // 1001 paise over 2 days in a 2-day month is 500.5 paise, which rounds up to 501.
        assertThat(RentCalculator.prorate(1001, 1, 2)).isEqualTo(501);
        // 1000 over 1 of 3 days is 333.33 paise, which rounds down to 333.
        assertThat(RentCalculator.prorate(1000, 1, 3)).isEqualTo(333);
    }

    @Test
    void fullMonthIsChargedExactly() {
        assertThat(RentCalculator.prorate(300000, 31, 31)).isEqualTo(300000);
        assertThat(RentCalculator.amountFor(300000, LocalDate.of(2026, 11, 15), null, DEC)).isEqualTo(300000);
    }

    @Test
    void checkInMidMonthIsProratedFromTheCheckInDay() {
        // Dec 20 to Dec 31 is 12 days.
        long expected = RentCalculator.prorate(300000, 12, 31);
        assertThat(RentCalculator.amountFor(300000, LocalDate.of(2026, 12, 20), null, DEC)).isEqualTo(expected);
        assertThat(expected).isEqualTo(116129);
    }

    @Test
    void checkoutDayIsNotCharged() {
        // Dec 1 to Dec 10 inclusive is 10 days; the Dec 11 checkout day is free.
        assertThat(RentCalculator.amountFor(300000, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 11), DEC))
                .isEqualTo(RentCalculator.prorate(300000, 10, 31));
    }

    @Test
    void checkoutOnTheCheckInDayChargesNothing() {
        assertThat(RentCalculator.amountFor(300000, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 5), DEC))
                .isZero();
    }

    @Test
    void stayThatCoversTheWholeMonthFromEarlierIsFullRent() {
        assertThat(RentCalculator.amountFor(300000, LocalDate.of(2026, 9, 3), null, DEC)).isEqualTo(300000);
    }

    @Test
    void stayOutsideTheMonthChargesNothing() {
        assertThat(RentCalculator.amountFor(300000, LocalDate.of(2027, 1, 4), null, DEC)).isZero();
        assertThat(RentCalculator.amountFor(300000, LocalDate.of(2026, 9, 3), LocalDate.of(2026, 11, 20), DEC))
                .isZero();
    }

    @Test
    void dueDateIsTheFifthOrTheCheckInDayWhenLater() {
        assertThat(RentCalculator.dueDate(DEC, LocalDate.of(2026, 11, 2), IST))
                .isEqualTo(LocalDate.of(2026, 12, 5).atStartOfDay(IST).toInstant());
        assertThat(RentCalculator.dueDate(DEC, LocalDate.of(2026, 12, 20), IST))
                .isEqualTo(LocalDate.of(2026, 12, 20).atStartOfDay(IST).toInstant());
    }

    @Test
    void displayShowsTwoDecimalPlaces() {
        assertThat(RentCalculator.display(150050)).isEqualTo("1500.50");
        assertThat(RentCalculator.display(7)).isEqualTo("0.07");
    }

    @Test
    void invalidDayCountsAreRejected() {
        assertThatThrownBy(() -> RentCalculator.prorate(100, 32, 31)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RentCalculator.prorate(-1, 1, 31)).isInstanceOf(IllegalArgumentException.class);
    }
}
