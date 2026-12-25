package com.pgmanagement.room.web;

import com.pgmanagement.common.security.JsonAuthErrors;
import com.pgmanagement.common.security.SecurityExceptionAdvice;
import com.pgmanagement.room.config.RoomSecurityConfig;
import com.pgmanagement.room.domain.AllocationStatus;
import com.pgmanagement.room.domain.BedAllocation;
import com.pgmanagement.room.domain.Room;
import com.pgmanagement.room.domain.RoomType;
import com.pgmanagement.room.service.AllocationService;
import com.pgmanagement.room.service.AllocationService.AllocationResult;
import com.pgmanagement.room.service.RoomService;
import com.pgmanagement.room.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {RoomController.class, BedController.class})
@Import({RoomSecurityConfig.class, JsonAuthErrors.class, SecurityExceptionAdvice.class})
class RoomWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RoomService rooms;

    @MockitoBean
    private AllocationService allocations;

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    @Test
    void everyEndpointNeedsAToken() throws Exception {
        mvc.perform(get("/api/rooms")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void residentsCanReadRoomsButNotCreateThem() throws Exception {
        when(rooms.list(isNull(), isNull(), anyInt(), anyInt())).thenReturn(new RoomService.RoomPage(List.of(), 0));
        mvc.perform(get("/api/rooms").header("Authorization", bearer("RESIDENT")))
                .andExpect(status().isOk());

        mvc.perform(post("/api/rooms").header("Authorization", bearer("RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(roomBody(2)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void managerCreatesARoomAndGetsItBack() throws Exception {
        Room room = new Room("A101", "Room A101", 1, RoomType.DOUBLE, 2);
        ReflectionTestUtils.setField(room, "id", "room-1");
        when(rooms.create(anyString(), anyString(), anyInt(), any(), anyInt())).thenReturn(room);

        mvc.perform(post("/api/rooms").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(roomBody(2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("room-1"))
                .andExpect(jsonPath("$.code").value("A101"));
    }

    @Test
    void zeroCapacityIsRejectedWithAFieldError() throws Exception {
        mvc.perform(post("/api/rooms").header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(roomBody(0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.capacity").exists());
    }

    @Test
    void firstAllocationReturns201() throws Exception {
        when(allocations.allocate("bed-1", "res-1")).thenReturn(new AllocationResult(allocation("a-1"), true));

        mvc.perform(post("/api/beds/bed-1/allocate").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"residentId\":\"res-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.allocationId").value("a-1"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void repeatedAllocationReturns200WithTheExistingRecord() throws Exception {
        when(allocations.allocate("bed-1", "res-1")).thenReturn(new AllocationResult(allocation("a-1"), false));

        mvc.perform(post("/api/beds/bed-1/allocate").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"residentId\":\"res-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allocationId").value("a-1"));
    }

    @Test
    void housekeepingStaffCannotAllocateBeds() throws Exception {
        mvc.perform(post("/api/beds/bed-1/allocate").header("Authorization", bearer("HOUSEKEEPING_STAFF"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"residentId\":\"res-1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void releaseWithoutAResidentIdIsRejected() throws Exception {
        mvc.perform(post("/api/beds/bed-1/release").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.residentId").exists());
    }

    @Test
    void statusChangeRejectsAnUnknownStatus() throws Exception {
        mvc.perform(patch("/api/beds/bed-1/status").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"BROKEN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void availableBedsAreVisibleToAnyStaffRole() throws Exception {
        when(rooms.availableBeds(RoomType.DOUBLE)).thenReturn(List.of());

        mvc.perform(get("/api/beds/available").param("type", "DOUBLE")
                        .header("Authorization", bearer("HOUSEKEEPING_STAFF")))
                .andExpect(status().isOk());
    }

    private static String bearer(String role) {
        return "Bearer " + TestKeys.tokenFor("user-" + role.toLowerCase(), List.of(role));
    }

    private static String roomBody(int capacity) {
        return "{\"code\":\"A101\",\"name\":\"Room A101\",\"floor\":1,\"type\":\"DOUBLE\",\"capacity\":" + capacity + "}";
    }

    private static BedAllocation allocation(String id) {
        BedAllocation allocation = new BedAllocation("bed-1", "room-1", "res-1", Instant.now());
        ReflectionTestUtils.setField(allocation, "id", id);
        return allocation;
    }
}
