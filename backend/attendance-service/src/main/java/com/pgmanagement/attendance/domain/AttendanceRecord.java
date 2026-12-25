package com.pgmanagement.attendance.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * One resident's attendance for one day. Matches "attendance" in attendance_db.
 *
 * The date is stored as "yyyy-MM-dd" text, which the schema requires. Text in that format sorts in date order, so
 * range queries on it are correct. The index "resident_day_unique" is created by infra/mongo/scripts/init-schema.js.
 */
@Document(collection = "attendance")
public class AttendanceRecord {

    @Id
    private String id;

    private String residentId;
    private String date;
    private AttendanceStatus status;
    private String markedBy;
    private String remarks;
    private Instant markedAt;

    protected AttendanceRecord() {
        // for Spring Data
    }

    public AttendanceRecord(String residentId, String date, AttendanceStatus status,
                            String markedBy, String remarks, Instant markedAt) {
        this.residentId = residentId;
        this.date = date;
        this.status = status;
        this.markedBy = markedBy;
        this.remarks = remarks;
        this.markedAt = markedAt;
    }

    public String getId() {
        return id;
    }

    public String getResidentId() {
        return residentId;
    }

    public String getDate() {
        return date;
    }

    public AttendanceStatus getStatus() {
        return status;
    }

    public String getMarkedBy() {
        return markedBy;
    }

    public String getRemarks() {
        return remarks;
    }

    public Instant getMarkedAt() {
        return markedAt;
    }
}
