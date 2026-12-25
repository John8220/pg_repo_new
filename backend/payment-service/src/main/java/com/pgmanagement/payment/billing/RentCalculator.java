package com.pgmanagement.payment.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Rent arithmetic. Pure functions, so every rule can be tested without a database.
 *
 * Stay days run from check-in up to, but not including, check-out. The checkout day is not charged.
 * A month the resident stays in full is charged the full monthly rent exactly. A partial month is prorated by
 * days stayed over days in that month, rounded half-up to the paisa.
 */
public final class RentCalculator {

    /** Rent falls due on this day of the billing month, or on the check-in date if that is later. */
    public static final int DUE_DAY = 5;

    private RentCalculator() {
    }

    /** monthly * days / daysInMonth, rounded half-up. The arithmetic stays in longs, so there is no float error. */
    public static long prorate(long monthlyMinor, long days, long daysInMonth) {
        if (monthlyMinor < 0) {
            throw new IllegalArgumentException("monthly rent cannot be negative");
        }
        if (daysInMonth <= 0 || days < 0 || days > daysInMonth) {
            throw new IllegalArgumentException("days must be between 0 and " + daysInMonth);
        }
        if (days == daysInMonth) {
            return monthlyMinor;
        }
        return (2 * monthlyMinor * days + daysInMonth) / (2 * daysInMonth);
    }

    /**
     * Amount due for one billing month.
     *
     * @param start the check-in date
     * @param end   the checkout date, or null while the resident is still in
     */
    public static long amountFor(long monthlyMinor, LocalDate start, LocalDate end, YearMonth month) {
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.atEndOfMonth();
        LocalDate from = start.isAfter(monthStart) ? start : monthStart;
        LocalDate lastChargedDay = end == null ? monthEnd : end.minusDays(1);
        LocalDate to = lastChargedDay.isBefore(monthEnd) ? lastChargedDay : monthEnd;
        if (to.isBefore(from)) {
            return 0L;
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        return prorate(monthlyMinor, days, month.lengthOfMonth());
    }

    /** The due instant: the fifth of the billing month, or the first charged day if the stay starts later. */
    public static Instant dueDate(YearMonth month, LocalDate start, ZoneId zone) {
        LocalDate due = month.atDay(DUE_DAY);
        LocalDate firstCharged = start.isAfter(month.atDay(1)) ? start : month.atDay(1);
        if (firstCharged.isAfter(due)) {
            due = firstCharged;
        }
        return due.atStartOfDay(zone).toInstant();
    }

    /** Formats paise as a decimal amount, for example 150050 becomes "1500.50". */
    public static String display(long minor) {
        return BigDecimal.valueOf(minor, 2).toPlainString();
    }
}
