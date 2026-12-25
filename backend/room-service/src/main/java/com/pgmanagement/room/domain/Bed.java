package com.pgmanagement.room.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A bed in a room. Matches the "beds" collection in room_db.
 *
 * Status changes go through atomic conditional updates in AllocationService, not through this class,
 * so the entity has no @Version. The partial unique index on currentResidentId (created by
 * infra/mongo/scripts/init-schema.js) guarantees a resident holds at most one bed.
 */
@Document(collection = "beds")
@CompoundIndexes({
        @CompoundIndex(name = "room_bed_unique", def = "{'roomId': 1, 'bedNumber': 1}", unique = true),
        @CompoundIndex(name = "status_room", def = "{'status': 1, 'roomId': 1}")
})
public class Bed {

    @Id
    private String id;

    private String roomId;

    private String bedNumber;

    private BedStatus status = BedStatus.AVAILABLE;

    private String currentResidentId;

    protected Bed() {
        // for Spring Data
    }

    public Bed(String roomId, String bedNumber) {
        this.roomId = roomId;
        this.bedNumber = bedNumber;
    }

    public String getId() {
        return id;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getBedNumber() {
        return bedNumber;
    }

    public BedStatus getStatus() {
        return status;
    }

    public String getCurrentResidentId() {
        return currentResidentId;
    }
}
