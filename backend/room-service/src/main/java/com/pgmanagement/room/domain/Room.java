package com.pgmanagement.room.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** A physical room. Its beds are separate documents. Matches the "rooms" collection in room_db. */
@Document(collection = "rooms")
public class Room {

    @Id
    private String id;

    @Indexed(name = "code_unique", unique = true)
    private String code;

    private String name;
    private int floor;
    private RoomType type;
    /** Number of beds created with the room. Fixed after creation; see RoomService. */
    private int capacity;
    private boolean active = true;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    protected Room() {
        // for Spring Data
    }

    public Room(String code, String name, int floor, RoomType type, int capacity) {
        this.code = code;
        this.name = name;
        this.floor = floor;
        this.type = type;
        this.capacity = capacity;
    }

    public void update(String name, int floor, RoomType type) {
        this.name = name;
        this.floor = floor;
        this.type = type;
        this.updatedAt = Instant.now();
    }

    public void deactivate() {
        this.active = false;
        this.updatedAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public int getFloor() {
        return floor;
    }

    public RoomType getType() {
        return type;
    }

    public int getCapacity() {
        return capacity;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
