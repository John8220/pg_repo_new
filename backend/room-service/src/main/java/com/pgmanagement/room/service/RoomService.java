package com.pgmanagement.room.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.room.domain.Bed;
import com.pgmanagement.room.domain.BedRepository;
import com.pgmanagement.room.domain.BedStatus;
import com.pgmanagement.room.domain.Room;
import com.pgmanagement.room.domain.RoomRepository;
import com.pgmanagement.room.domain.RoomType;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/**
 * Room CRUD, occupancy, and the list of free beds.
 *
 * A room's beds are created with it. Capacity is therefore the bed count, and it is fixed after creation,
 * so occupied beds cannot disappear. Rooms are deactivated, not deleted, so history stays intact.
 */
@Service
public class RoomService {

    public static final int MAX_CAPACITY = 50;

    private final RoomRepository rooms;
    private final BedRepository beds;
    private final MongoTemplate mongo;

    public RoomService(RoomRepository rooms, BedRepository beds, MongoTemplate mongo) {
        this.rooms = rooms;
        this.beds = beds;
        this.mongo = mongo;
    }

    @Transactional
    public Room create(String code, String name, int floor, RoomType type, int capacity) {
        if (capacity < 1 || capacity > MAX_CAPACITY) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Capacity must be between 1 and " + MAX_CAPACITY);
        }
        String normalisedCode = code.trim().toUpperCase(Locale.ROOT);
        if (rooms.existsByCode(normalisedCode)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "A room with this code already exists");
        }

        Room room = rooms.save(new Room(normalisedCode, name.trim(), floor, type, capacity));
        List<Bed> roomBeds = IntStream.rangeClosed(1, capacity)
                .mapToObj(n -> new Bed(room.getId(), bedNumber(n)))
                .toList();
        beds.saveAll(roomBeds);
        return room;
    }

    public Room get(String roomId) {
        return rooms.findById(roomId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Room not found"));
    }

    @Transactional
    public Room update(String roomId, String name, int floor, RoomType type) {
        Room room = get(roomId);
        room.update(name.trim(), floor, type);
        return rooms.save(room);
    }

    @Transactional
    public void deactivate(String roomId) {
        Room room = get(roomId);
        if (beds.countByRoomIdAndStatus(roomId, BedStatus.OCCUPIED) > 0) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "The room has occupied beds. Release them before deactivating it");
        }
        room.deactivate();
        rooms.save(room);
    }

    public RoomPage list(RoomType type, Integer floor, int page, int size) {
        Criteria criteria = Criteria.where("active").is(true);
        if (type != null) {
            criteria = criteria.and("type").is(type);
        }
        if (floor != null) {
            criteria = criteria.and("floor").is(floor);
        }
        long total = mongo.count(new Query(criteria), Room.class);
        List<Room> content = mongo.find(
                new Query(criteria).with(PageRequest.of(page, size, Sort.by("code"))), Room.class);
        return new RoomPage(content, total);
    }

    public List<Bed> bedsOf(String roomId) {
        get(roomId);
        return beds.findByRoomIdOrderByBedNumberAsc(roomId);
    }

    public Occupancy occupancy(String roomId) {
        Room room = get(roomId);
        return new Occupancy(
                room.getId(),
                room.getCode(),
                room.getCapacity(),
                beds.countByRoomIdAndStatus(roomId, BedStatus.OCCUPIED),
                beds.countByRoomIdAndStatus(roomId, BedStatus.AVAILABLE),
                beds.countByRoomIdAndStatus(roomId, BedStatus.MAINTENANCE));
    }

    /** Available beds in active rooms, optionally of one room type. */
    public List<Bed> availableBeds(RoomType type) {
        List<Room> candidates = type == null ? rooms.findByActiveTrue() : rooms.findByActiveTrueAndType(type);
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<String> roomIds = candidates.stream().map(Room::getId).toList();
        return beds.findByStatusAndRoomIdIn(BedStatus.AVAILABLE, roomIds);
    }

    public record RoomPage(List<Room> content, long total) {
    }

    public record Occupancy(String roomId, String roomCode, int capacity,
                            long occupied, long available, long maintenance) {
    }

    /** Bed numbers are zero-padded so they sort correctly: B01, B02, ... B10. */
    static String bedNumber(int n) {
        return String.format(Locale.ROOT, "B%02d", n);
    }
}
