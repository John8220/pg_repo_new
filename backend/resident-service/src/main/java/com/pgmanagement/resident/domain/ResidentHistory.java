package com.pgmanagement.resident.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** One entry in a resident's timeline. Append-only. Matches "resident_history" in resident_db. */
@Document(collection = "resident_history")
@CompoundIndex(name = "resident_timeline", def = "{'residentId': 1, 'at': -1}")
public class ResidentHistory {

    @Id
    private String id;

    private String residentId;
    private String event;
    private Instant at;
    private String byUserId;
    private String detail;

    protected ResidentHistory() {
        // for Spring Data
    }

    public ResidentHistory(String residentId, String event, Instant at, String byUserId, String detail) {
        this.residentId = residentId;
        this.event = event;
        this.at = at;
        this.byUserId = byUserId;
        this.detail = detail;
    }

    public String getId() {
        return id;
    }

    public String getResidentId() {
        return residentId;
    }

    public String getEvent() {
        return event;
    }

    public Instant getAt() {
        return at;
    }

    public String getByUserId() {
        return byUserId;
    }

    public String getDetail() {
        return detail;
    }
}
