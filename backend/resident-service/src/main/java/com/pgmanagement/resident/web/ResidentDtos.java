package com.pgmanagement.resident.web;

import com.pgmanagement.resident.domain.IdProofType;
import com.pgmanagement.resident.domain.Resident;
import com.pgmanagement.resident.domain.ResidentHistory;
import com.pgmanagement.resident.domain.ResidentStatus;
import com.pgmanagement.resident.service.ResidentService.Profile;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;

public final class ResidentDtos {

    private ResidentDtos() {
    }

    private static final String PHONE = "^[+0-9 ()-]{6,20}$";

    /** Names: letters, numbers and common punctuation, with at least two letters. */
    static final String NAME_PATTERN = "(?=(?:.*\\p{L}){2})[\\p{L}\\p{N}][\\p{L}\\p{N} .,'()/&-]*";

    public record RegisterRequest(
            @NotBlank @Size(max = 60) @Pattern(regexp = NAME_PATTERN, message = "use letters, numbers and . , \' ( ) / & - only, with at least two letters") String firstName,
            @NotBlank @Size(max = 60) @Pattern(regexp = NAME_PATTERN, message = "use letters, numbers and . , \' ( ) / & - only, with at least two letters") String lastName,
            @NotBlank @Pattern(regexp = PHONE, message = "must be a phone number") String phone,
            @Email @Size(max = 120) String email,
            @NotNull IdProofType idProofType,
            @NotBlank @Size(min = 4, max = 30) String idNumber,
            @Size(max = 120) String emergencyContactName,
            @Pattern(regexp = PHONE, message = "must be a phone number") String emergencyContactPhone) {

        public Profile profile() {
            return new Profile(firstName, lastName, phone, email, emergencyContactName, emergencyContactPhone);
        }
    }

    /** Profile edits. The ID proof is fixed at registration and can't be changed here. */
    public record UpdateRequest(
            @NotBlank @Size(max = 60) @Pattern(regexp = NAME_PATTERN, message = "use letters, numbers and . , \' ( ) / & - only, with at least two letters") String firstName,
            @NotBlank @Size(max = 60) @Pattern(regexp = NAME_PATTERN, message = "use letters, numbers and . , \' ( ) / & - only, with at least two letters") String lastName,
            @NotBlank @Pattern(regexp = PHONE, message = "must be a phone number") String phone,
            @Email @Size(max = 120) String email,
            @Size(max = 120) String emergencyContactName,
            @Pattern(regexp = PHONE, message = "must be a phone number") String emergencyContactPhone) {

        public Profile profile() {
            return new Profile(firstName, lastName, phone, email, emergencyContactName, emergencyContactPhone);
        }
    }

    public record CheckInRequest(
            @NotBlank @Size(max = 64) String bedId,
            LocalDate checkInDate) {
    }

    public record CheckOutRequest(LocalDate checkOutDate) {
    }

    public record ResidentResponse(
            String id,
            String fullName,
            String firstName,
            String lastName,
            String phone,
            String email,
            IdProofType idProofType,
            String idNumberMasked,
            String emergencyContactName,
            String emergencyContactPhone,
            ResidentStatus status,
            String roomId,
            String bedId,
            LocalDate checkInDate,
            LocalDate checkOutDate) {

        public static ResidentResponse from(Resident r) {
            return new ResidentResponse(r.getId(), r.getFullName(), r.getFirstName(), r.getLastName(),
                    r.getPhone(), r.getEmail(), r.getIdProofType(), r.getIdNumberMasked(),
                    r.getEmergencyContactName(), r.getEmergencyContactPhone(), r.getStatus(),
                    r.getRoomId(), r.getBedId(), r.getCheckInDate(), r.getCheckOutDate());
        }
    }

    public record HistoryResponse(String event, Instant at, String byUserId, String detail) {

        public static HistoryResponse from(ResidentHistory h) {
            return new HistoryResponse(h.getEvent(), h.getAt(), h.getByUserId(), h.getDetail());
        }
    }
}
