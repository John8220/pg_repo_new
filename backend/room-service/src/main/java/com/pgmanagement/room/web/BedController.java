package com.pgmanagement.room.web;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.room.domain.Bed;
import com.pgmanagement.room.domain.RoomType;
import com.pgmanagement.room.service.AllocationService;
import com.pgmanagement.room.service.AllocationService.AllocationResult;
import com.pgmanagement.room.service.RoomService;
import com.pgmanagement.room.web.BedDtos.AllocateRequest;
import com.pgmanagement.room.web.BedDtos.AllocationResponse;
import com.pgmanagement.room.web.BedDtos.BedResponse;
import com.pgmanagement.room.web.BedDtos.BedStatusRequest;
import com.pgmanagement.room.web.BedDtos.ReleaseRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/beds")
@Validated
public class BedController {

    private final RoomService rooms;
    private final AllocationService allocations;

    public BedController(RoomService rooms, AllocationService allocations) {
        this.rooms = rooms;
        this.allocations = allocations;
    }

    @GetMapping("/available")
    public List<BedResponse> available(@RequestParam(required = false) RoomType type) {
        return rooms.availableBeds(type).stream().map(BedResponse::from).toList();
    }

    @GetMapping("/{bedId}")
    public BedResponse get(@PathVariable String bedId) {
        return BedResponse.from(allocations.getBed(bedId));
    }

    /**
     * 201 when the bed was allocated now. 200 when this resident already held this bed
     * (a repeated request), with the existing allocation and no second event.
     */
    @PostMapping("/{bedId}/allocate")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public ResponseEntity<AllocationResponse> allocate(@PathVariable String bedId,
                                                       @Valid @RequestBody AllocateRequest request) {
        AllocationResult result = allocations.allocate(bedId, request.residentId());
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(AllocationResponse.from(result.allocation()));
    }

    @PostMapping("/{bedId}/release")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public AllocationResponse release(@PathVariable String bedId, @Valid @RequestBody ReleaseRequest request) {
        return AllocationResponse.from(allocations.release(bedId, request.residentId()));
    }

    @PatchMapping("/{bedId}/status")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public BedResponse changeStatus(@PathVariable String bedId, @Valid @RequestBody BedStatusRequest request) {
        Bed bed = allocations.changeStatus(bedId, request.status());
        return BedResponse.from(bed);
    }

    /** The resident's current bed, for the Resident Service and for staff. */
    @GetMapping("/allocations/active")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public AllocationResponse activeAllocation(@RequestParam @NotBlank String residentId) {
        return allocations.activeAllocationFor(residentId)
                .map(AllocationResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                        "This resident has no active bed"));
    }
}
