package com.pgmanagement.payment.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * The PG's business settings. A single document with the fixed id "default" in "pg_settings".
 * Money is in paise, like every other amount in this service.
 */
@Document(collection = "pg_settings")
public class PgSettings {

    public static final String ID = "default";

    @Id
    private String id = ID;
    private String pgName;
    private String address;
    private String phone;
    private String gstNumber;
    private long defaultRentMinor;
    private int dueDay;
    private long lateFeeMinor;
    private Instant updatedAt;

    protected PgSettings() {
        // for Spring Data
    }

    public PgSettings(String pgName, String address, String phone, String gstNumber,
                      long defaultRentMinor, int dueDay, long lateFeeMinor, Instant now) {
        this.pgName = pgName;
        this.address = address;
        this.phone = phone;
        this.gstNumber = gstNumber;
        this.defaultRentMinor = defaultRentMinor;
        this.dueDay = dueDay;
        this.lateFeeMinor = lateFeeMinor;
        this.updatedAt = now;
    }

    /** Defaults used until an admin saves the settings. */
    public static PgSettings defaults(Instant now) {
        return new PgSettings("", "", "", "", 0L, 5, 0L, now);
    }

    public String getId() { return id; }
    public String getPgName() { return pgName; }
    public String getAddress() { return address; }
    public String getPhone() { return phone; }
    public String getGstNumber() { return gstNumber; }
    public long getDefaultRentMinor() { return defaultRentMinor; }
    public int getDueDay() { return dueDay; }
    public long getLateFeeMinor() { return lateFeeMinor; }
    public Instant getUpdatedAt() { return updatedAt; }
}
