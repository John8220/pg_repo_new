package com.pgmanagement.resident.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** Declarative client for the Room Service's bed endpoints. Used only through {@link RoomGateway}. */
@FeignClient(name = "room-service", path = "/api/beds")
public interface RoomClient {

    @PostMapping("/{bedId}/allocate")
    AllocationReply allocate(@PathVariable("bedId") String bedId, @RequestBody ResidentRef body);

    @PostMapping("/{bedId}/release")
    AllocationReply release(@PathVariable("bedId") String bedId, @RequestBody ResidentRef body);

    record ResidentRef(String residentId) {
    }
}
