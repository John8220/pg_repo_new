package com.pgmanagement.attendance.service;

import com.pgmanagement.attendance.domain.AttendanceRecord;
import com.pgmanagement.attendance.domain.AttendanceRepository;
import com.pgmanagement.attendance.domain.AttendanceStatus;
import com.pgmanagement.attendance.service.AttendanceService.Entry;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AttendanceServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

    private AttendanceRepository records;
    private AttendanceService service;

    @BeforeEach
    void setUp() {
        records = mock(AttendanceRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-25T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
        service = new AttendanceService(records, clock);
        when(records.insert(any(AttendanceRecord.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static BusinessException error(Runnable action) {
        try {
            action.run();
        } catch (BusinessException e) {
            return e;
        }
        throw new AssertionError("expected a BusinessException");
    }

    @Test
    void marksTodayAndStoresTheDayAsText() {
        AttendanceRecord saved = service.mark("res-1", TODAY, AttendanceStatus.PRESENT, null, "manager-1");

        assertThat(saved.getDate()).isEqualTo("2026-12-25");
        assertThat(saved.getStatus()).isEqualTo(AttendanceStatus.PRESENT);
        assertThat(saved.getMarkedBy()).isEqualTo("manager-1");
    }

    @Test
    void secondMarkForTheSameDayIsRefused() {
        when(records.existsByResidentIdAndDate("res-1", "2026-12-25")).thenReturn(true);

        BusinessException e = error(() -> service.mark("res-1", TODAY, AttendanceStatus.ABSENT, null, "m"));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ATTENDANCE_ALREADY_MARKED);
        verify(records, never()).insert(any(AttendanceRecord.class));
    }

    @Test
    void racingDuplicateIsCaughtByTheUniqueIndex() {
        when(records.insert(any(AttendanceRecord.class))).thenThrow(new DuplicateKeyException("resident_day_unique"));

        BusinessException e = error(() -> service.mark("res-1", TODAY, AttendanceStatus.PRESENT, null, "m"));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ATTENDANCE_ALREADY_MARKED);
    }

    @Test
    void futureDatesAreRefused() {
        BusinessException e = error(() ->
                service.mark("res-1", TODAY.plusDays(1), AttendanceStatus.PRESENT, null, "m"));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
        verify(records, never()).insert(any(AttendanceRecord.class));
    }

    @Test
    void bulkMarkingReportsResidentsAlreadyMarked() {
        when(records.existsByResidentIdAndDate("res-2", "2026-12-25")).thenReturn(true);

        AttendanceService.BulkResult result = service.markAll(TODAY, List.of(
                new Entry("res-1", AttendanceStatus.PRESENT, null),
                new Entry("res-2", AttendanceStatus.LEAVE, "home visit")), "manager-1");

        assertThat(result.marked()).extracting(AttendanceRecord::getResidentId).containsExactly("res-1");
        assertThat(result.alreadyMarked()).containsExactly("res-2");
    }

    @Test
    void monthlyPercentageCountsMarkedDaysAndLeaveIsNotPresent() {
        AttendanceRecord p1 = new AttendanceRecord("res-1", "2026-12-01", AttendanceStatus.PRESENT, "m", null, Instant.now());
        AttendanceRecord p2 = new AttendanceRecord("res-1", "2026-12-02", AttendanceStatus.PRESENT, "m", null, Instant.now());
        AttendanceRecord a1 = new AttendanceRecord("res-1", "2026-12-03", AttendanceStatus.ABSENT, "m", null, Instant.now());
        AttendanceRecord l1 = new AttendanceRecord("res-1", "2026-12-04", AttendanceStatus.LEAVE, "m", null, Instant.now());
        when(records.findByDateBetween("2026-12-01", "2026-12-31")).thenReturn(List.of(p1, p2, a1, l1));

        List<AttendanceService.MonthlyRow> rows = service.monthlyReport(YearMonth.of(2026, 12));

        assertThat(rows).hasSize(1);
        AttendanceService.MonthlyRow row = rows.get(0);
        assertThat(row.present()).isEqualTo(2);
        assertThat(row.absent()).isEqualTo(1);
        assertThat(row.leave()).isEqualTo(1);
        assertThat(row.daysMarked()).isEqualTo(4);
        assertThat(row.attendancePercent()).isEqualTo(50.0);
    }

    @Test
    void historyDefaultsToTheWholeRangeWhenNoDatesGiven() {
        service.history("res-1", null, null);

        verify(records).findByResidentIdAndDateBetweenOrderByDateAsc(anyString(), anyString(), anyString());
    }
}
