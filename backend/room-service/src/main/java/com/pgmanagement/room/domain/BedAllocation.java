package com.pgmanagement.room.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * One row per stay in a bed. Released rows are kept as history.
 * The partial unique index on bedId where status is ACTIVE is created by init-schema.js, so the database rejects
 * a second active allocation for the same bed even if application logic fails.
 */
@Document(collection = "bed_allocations")
@CompoundIndex(name = "resident_history", def = "{'residentId': 1, 'allocatedAt': -1}")
public class BedAllocation {

    @Id
    private String id;

    private String bedId;
    private String roomId;
    private String residentId;

    private AllocationStatus status;
    private Instant allocatedAt;
    private Instant releasedAt;

    protected BedAllocation() {
        // for Spring Data
    }

    public BedAllocation(String bedId, String roomId, String residentId, Instant allocatedAt) {
        this.bedId = bedId;
        this.roomId = roomId;
        this.residentId = residentId;
        this.allocatedAt = allocatedAt;
        this.status = AllocationStatus.ACTIVE;
    }

    public void release(Instant at) {
        this.status = AllocationStatus.RELEASED;
        this.releasedAt = at;
    }

    public String getId() {
        return id;
    }

    public String getBedId() {
        return bedId;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getResidentId() {
        return residentId;
    }

    public AllocationStatus getStatus() {
        return status;
    }

    public Instant getAllocatedAt() {
        return allocatedAt;
    }

    public Instant getReleasedAt() {
        return releasedAt;
    }
}
