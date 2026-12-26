package com.pgmanagement.room.web;

import com.pgmanagement.room.domain.Room;
import com.pgmanagement.room.domain.RoomType;
import com.pgmanagement.room.service.RoomService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class RoomDtos {

    private RoomDtos() {
    }

    /** Names: letters, numbers and common punctuation, with at least two letters. */
    static final String NAME_PATTERN = "(?=(?:.*\\p{L}){2})[\\p{L}\\p{N}][\\p{L}\\p{N} .,'()/&-]*";

    public record CreateRoomRequest(
            @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9-]+") String code,
            @NotBlank @Size(max = 100) @Pattern(regexp = NAME_PATTERN, message = "use letters, numbers and . , \' ( ) / & - only, with at least two letters") String name,
            @Min(-5) @Max(50) int floor,
            @NotNull RoomType type,
            @Min(1) @Max(RoomService.MAX_CAPACITY) int capacity) {
    }

    /** Code and capacity cannot change after creation. */
    public record UpdateRoomRequest(
            @NotBlank @Size(max = 100) @Pattern(regexp = NAME_PATTERN, message = "use letters, numbers and . , \' ( ) / & - only, with at least two letters") String name,
            @Min(-5) @Max(50) int floor,
            @NotNull RoomType type) {
    }

    public record RoomResponse(String id, String code, String name, int floor,
                               RoomType type, int capacity, boolean active) {

        public static RoomResponse from(Room room) {
            return new RoomResponse(room.getId(), room.getCode(), room.getName(), room.getFloor(),
                    room.getType(), room.getCapacity(), room.isActive());
        }
    }

    public record OccupancyResponse(String roomId, String roomCode, int capacity,
                                    long occupied, long available, long maintenance) {

        public static OccupancyResponse from(RoomService.Occupancy occupancy) {
            return new OccupancyResponse(occupancy.roomId(), occupancy.roomCode(), occupancy.capacity(),
                    occupancy.occupied(), occupancy.available(), occupancy.maintenance());
        }
    }
}
