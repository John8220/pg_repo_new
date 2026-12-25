package com.pgmanagement.resident.domain;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A resident and their current stay. Matches the "residents" collection in resident_db.
 *
 * The ID-proof number is stored masked (last four characters only). The full number is never persisted.
 * Bed and room IDs are references to the Room Service; the bed itself is owned there.
 */
@Document(collection = "residents")
public class Resident {

    @Id
    private String id;

    private String firstName;
    private String lastName;
    private String phone;
    private String email;

    private IdProofType idProofType;
    private String idNumberMasked;

    private String emergencyContactName;
    private String emergencyContactPhone;

    @Indexed(name = "status")
    private ResidentStatus status = ResidentStatus.REGISTERED;

    @Indexed(name = "room")
    private String roomId;
    private String bedId;

    private LocalDate checkInDate;
    private LocalDate checkOutDate;

    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    /** Optimistic lock. A profile edit and a check-in on the same resident cannot overwrite each other. */
    @Version
    private Long version;

    protected Resident() {
        // for Spring Data
    }

    public Resident(String firstName, String lastName, String phone, String email,
                    IdProofType idProofType, String idNumberMasked,
                    String emergencyContactName, String emergencyContactPhone) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.phone = phone;
        this.email = email;
        this.idProofType = idProofType;
        this.idNumberMasked = idNumberMasked;
        this.emergencyContactName = emergencyContactName;
        this.emergencyContactPhone = emergencyContactPhone;
    }

    public void updateProfile(String firstName, String lastName, String phone, String email,
                              String emergencyContactName, String emergencyContactPhone) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.phone = phone;
        this.email = email;
        this.emergencyContactName = emergencyContactName;
        this.emergencyContactPhone = emergencyContactPhone;
        this.updatedAt = Instant.now();
    }

    /** Checked before a bed is requested, so a refused check-in never touches the Room Service. */
    public void requireCanCheckIn() {
        if (status != ResidentStatus.REGISTERED) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only a registered resident can check in; this resident is " + status);
        }
    }

    public void requireCanCheckOut() {
        if (status != ResidentStatus.CHECKED_IN) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only a checked-in resident can check out; this resident is " + status);
        }
    }

    public void checkIn(String roomId, String bedId, LocalDate date) {
        requireCanCheckIn();
        this.status = ResidentStatus.CHECKED_IN;
        this.roomId = roomId;
        this.bedId = bedId;
        this.checkInDate = date;
        this.updatedAt = Instant.now();
    }

    public void checkOut(LocalDate date) {
        requireCanCheckOut();
        if (checkInDate != null && date.isBefore(checkInDate)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "The check-out date cannot be before the check-in date");
        }
        this.status = ResidentStatus.CHECKED_OUT;
        this.roomId = null;
        this.bedId = null;
        this.checkOutDate = date;
        this.updatedAt = Instant.now();
    }

    /** Keeps only the last four characters, for example "XXXXXXXX1234". */
    public static String mask(String idNumber) {
        String trimmed = idNumber.trim();
        if (trimmed.length() <= 4) {
            return "XXXX";
        }
        return "X".repeat(trimmed.length() - 4) + trimmed.substring(trimmed.length() - 4);
    }

    public String getId() {
        return id;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public IdProofType getIdProofType() {
        return idProofType;
    }

    public String getIdNumberMasked() {
        return idNumberMasked;
    }

    public String getEmergencyContactName() {
        return emergencyContactName;
    }

    public String getEmergencyContactPhone() {
        return emergencyContactPhone;
    }

    public ResidentStatus getStatus() {
        return status;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getBedId() {
        return bedId;
    }

    public LocalDate getCheckInDate() {
        return checkInDate;
    }

    public LocalDate getCheckOutDate() {
        return checkOutDate;
    }
}
