package com.pgmanagement.room.web;

import com.pgmanagement.common.web.PageResponse;
import com.pgmanagement.room.domain.Bed;
import com.pgmanagement.room.domain.RoomType;
import com.pgmanagement.room.service.RoomService;
import com.pgmanagement.room.web.BedDtos.BedResponse;
import com.pgmanagement.room.web.RoomDtos.CreateRoomRequest;
import com.pgmanagement.room.web.RoomDtos.OccupancyResponse;
import com.pgmanagement.room.web.RoomDtos.RoomResponse;
import com.pgmanagement.room.web.RoomDtos.UpdateRoomRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/rooms")
@Validated
public class RoomController {

    private final RoomService rooms;

    public RoomController(RoomService rooms) {
        this.rooms = rooms;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public RoomResponse create(@Valid @RequestBody CreateRoomRequest request) {
        return RoomResponse.from(rooms.create(request.code(), request.name(), request.floor(),
                request.type(), request.capacity()));
    }

    @GetMapping
    public PageResponse<RoomResponse> list(
            @RequestParam(required = false) RoomType type,
            @RequestParam(required = false) Integer floor,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        RoomService.RoomPage result = rooms.list(type, floor, page, size);
        List<RoomResponse> content = result.content().stream().map(RoomResponse::from).toList();
        return PageResponse.of(content, page, size, result.total());
    }

    @GetMapping("/{id}")
    public RoomResponse get(@PathVariable String id) {
        return RoomResponse.from(rooms.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public RoomResponse update(@PathVariable String id, @Valid @RequestBody UpdateRoomRequest request) {
        return RoomResponse.from(rooms.update(id, request.name(), request.floor(), request.type()));
    }

    /** Deactivates the room. Refused while any bed is occupied. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public void deactivate(@PathVariable String id) {
        rooms.deactivate(id);
    }

    @GetMapping("/{id}/beds")
    public List<BedResponse> beds(@PathVariable String id) {
        return rooms.bedsOf(id).stream().map(BedResponse::from).toList();
    }

    @GetMapping("/{id}/occupancy")
    public OccupancyResponse occupancy(@PathVariable String id) {
        return OccupancyResponse.from(rooms.occupancy(id));
    }
}
