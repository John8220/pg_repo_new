package com.pgmanagement.resident.domain;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResidentTest {

    private static Resident newResident() {
        return new Resident("Asha", "Rao", "+91 98450 00000", null,
                IdProofType.AADHAAR, Resident.mask("123412341234"), null, null);
    }

    @Test
    void maskKeepsOnlyTheLastFourCharacters() {
        assertThat(Resident.mask("123412341234")).isEqualTo("XXXXXXXX1234");
        assertThat(Resident.mask("  AB12 ")).isEqualTo("XXXX");
    }

    @Test
    void checkInMovesARegisteredResidentIntoABed() {
        Resident resident = newResident();
        resident.checkIn("room-1", "bed-1", LocalDate.of(2026, 1, 10));

        assertThat(resident.getStatus()).isEqualTo(ResidentStatus.CHECKED_IN);
        assertThat(resident.getRoomId()).isEqualTo("room-1");
        assertThat(resident.getBedId()).isEqualTo("bed-1");
        assertThat(resident.getCheckInDate()).isEqualTo(LocalDate.of(2026, 1, 10));
    }

    @Test
    void secondCheckInIsRefused() {
        Resident resident = newResident();
        resident.checkIn("room-1", "bed-1", LocalDate.of(2026, 1, 10));

        assertThatThrownBy(() -> resident.checkIn("room-1", "bed-2", LocalDate.of(2026, 1, 11)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
    }

    @Test
    void checkOutClearsTheBedAndRecordsTheDate() {
        Resident resident = newResident();
        resident.checkIn("room-1", "bed-1", LocalDate.of(2026, 1, 10));
        resident.checkOut(LocalDate.of(2026, 2, 10));

        assertThat(resident.getStatus()).isEqualTo(ResidentStatus.CHECKED_OUT);
        assertThat(resident.getBedId()).isNull();
        assertThat(resident.getRoomId()).isNull();
        assertThat(resident.getCheckOutDate()).isEqualTo(LocalDate.of(2026, 2, 10));
    }

    @Test
    void checkOutBeforeCheckInIsRefused() {
        Resident resident = newResident();
        resident.checkIn("room-1", "bed-1", LocalDate.of(2026, 1, 10));

        assertThatThrownBy(() -> resident.checkOut(LocalDate.of(2026, 1, 9)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void checkOutOfARegisteredResidentIsRefused() {
        assertThatThrownBy(() -> newResident().checkOut(LocalDate.of(2026, 1, 9)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
    }
}
