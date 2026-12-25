package com.pgmanagement.attendance.web;

import com.pgmanagement.attendance.domain.AttendanceRecord;
import com.pgmanagement.attendance.domain.AttendanceStatus;
import com.pgmanagement.attendance.service.AttendanceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class AttendanceDtos {

    private AttendanceDtos() {
    }

    public record MarkRequest(
            @NotBlank @Size(max = 64) String residentId,
            @NotNull LocalDate date,
            @NotNull AttendanceStatus status,
            @Size(max = 200) String remarks) {
    }

    public record BulkRequest(
            @NotNull LocalDate date,
            @NotEmpty @Size(max = 500) List<@Valid BulkEntry> entries) {
    }

    public record BulkEntry(
            @NotBlank @Size(max = 64) String residentId,
            @NotNull AttendanceStatus status,
            @Size(max = 200) String remarks) {
    }

    public record RecordResponse(String id, String residentId, String date, AttendanceStatus status,
                                 String remarks, String markedBy, Instant markedAt) {

        public static RecordResponse from(AttendanceRecord r) {
            return new RecordResponse(r.getId(), r.getResidentId(), r.getDate(), r.getStatus(),
                    r.getRemarks(), r.getMarkedBy(), r.getMarkedAt());
        }
    }

    public record BulkResponse(List<RecordResponse> marked, List<String> alreadyMarked) {

        public static BulkResponse from(AttendanceService.BulkResult result) {
            return new BulkResponse(result.marked().stream().map(RecordResponse::from).toList(),
                    result.alreadyMarked());
        }
    }
}
