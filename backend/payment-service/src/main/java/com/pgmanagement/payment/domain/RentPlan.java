package com.pgmanagement.payment.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * A resident's monthly rent and stay window. Matches "rent_plans" in payment_db.
 *
 * The plan is created by a manager with a rent amount. The stay window is set from the check-in and check-out
 * events. Dates are stored as "yyyy-MM-dd" text, like the other date fields in this database.
 */
@Document(collection = "rent_plans")
public class RentPlan {

    @Id
    private String id;

    private String residentId;
    private long monthlyRentMinor;
    private String startDate;
    private String endDate;
    private Instant updatedAt;

    protected RentPlan() {
        // for Spring Data
    }

    public RentPlan(String residentId, long monthlyRentMinor, Instant now) {
        this.residentId = residentId;
        this.monthlyRentMinor = monthlyRentMinor;
        this.updatedAt = now;
    }

    public void setMonthlyRent(long monthlyRentMinor, Instant now) {
        this.monthlyRentMinor = monthlyRentMinor;
        this.updatedAt = now;
    }

    public void startStay(LocalDate checkIn, Instant now) {
        this.startDate = checkIn.toString();
        this.endDate = null;
        this.updatedAt = now;
    }

    public void endStay(LocalDate checkOut, Instant now) {
        this.endDate = checkOut.toString();
        this.updatedAt = now;
    }

    /** True if the stay covers any day of the month. Checkout day is excluded, as in RentCalculator. */
    public boolean overlaps(YearMonth month) {
        if (start() == null) {
            return false;
        }
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.atEndOfMonth();
        LocalDate end = end();
        return !start().isAfter(monthEnd) && (end == null || end.isAfter(monthStart));
    }

    public String getId() {
        return id;
    }

    public String getResidentId() {
        return residentId;
    }

    public long getMonthlyRentMinor() {
        return monthlyRentMinor;
    }

    public LocalDate start() {
        return startDate == null ? null : LocalDate.parse(startDate);
    }

    public LocalDate end() {
        return endDate == null ? null : LocalDate.parse(endDate);
    }

    public String getStartDate() {
        return startDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
