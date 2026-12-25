package com.pgmanagement.resident.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.resident.client.RoomClient.ResidentRef;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import feign.Response;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RoomGatewayTest {

    private static final String URL = "http://room-service/api/beds/bed-1/allocate";

    private final RoomClient client = mock(RoomClient.class);
    private final RoomGateway gateway = new RoomGateway(client, new ObjectMapper());

    private static Request request() {
        return Request.create(Request.HttpMethod.POST, URL, Map.of(), null, StandardCharsets.UTF_8,
                new RequestTemplate());
    }

    private static FeignException httpError(int status, String body) {
        Response response = Response.builder()
                .status(status)
                .reason("test")
                .request(request())
                .headers(Map.of())
                .body(body, StandardCharsets.UTF_8)
                .build();
        return FeignException.errorStatus("RoomClient#allocate", response);
    }

    /** Feign reports "no response" (refused connection, timeout) as status -1. */
    private static FeignException noResponse() {
        return httpError(-1, "");
    }

    @Test
    void successfulAllocationIsReturned() {
        AllocationReply reply = new AllocationReply("alloc-1", "bed-1", "room-1", "res-1",
                "ALLOCATED", Instant.now(), null);
        when(client.allocate(anyString(), any(ResidentRef.class))).thenReturn(reply);

        assertThat(gateway.allocate("bed-1", "res-1")).isEqualTo(reply);
    }

    @Test
    void refusalIsFinalAndNotRetried() {
        when(client.allocate(anyString(), any(ResidentRef.class)))
                .thenThrow(httpError(409, "{\"code\":\"BED_ALREADY_ALLOCATED\"}"));

        assertThatThrownBy(() -> gateway.allocate("bed-1", "res-1"))
                .isInstanceOfSatisfying(RoomRejectedException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.BED_ALREADY_ALLOCATED));
        verify(client, times(1)).allocate(anyString(), any(ResidentRef.class));
    }

    @Test
    void unknownRefusalCodeIsTreatedAsDependencyFailure() {
        when(client.allocate(anyString(), any(ResidentRef.class)))
                .thenThrow(httpError(400, "not json"));

        assertThatThrownBy(() -> gateway.allocate("bed-1", "res-1"))
                .isInstanceOfSatisfying(RoomRejectedException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }

    @Test
    void serverErrorIsRetriedThenReportedUnavailable() {
        when(client.allocate(anyString(), any(ResidentRef.class)))
                .thenThrow(httpError(503, ""));

        assertThatThrownBy(() -> gateway.allocate("bed-1", "res-1"))
                .isInstanceOf(RoomUnavailableException.class);
        verify(client, times(RoomGateway.MAX_ATTEMPTS)).allocate(anyString(), any(ResidentRef.class));
    }

    @Test
    void connectionFailureIsRetriedThenReportedUnavailable() {
        when(client.allocate(anyString(), any(ResidentRef.class)))
                .thenThrow(noResponse());

        assertThatThrownBy(() -> gateway.allocate("bed-1", "res-1"))
                .isInstanceOf(RoomUnavailableException.class);
    }
}
