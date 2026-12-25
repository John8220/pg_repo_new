package com.pgmanagement.attendance.service;

import com.pgmanagement.attendance.domain.AttendanceRecord;
import com.pgmanagement.attendance.domain.AttendanceRepository;
import com.pgmanagement.attendance.domain.AttendanceStatus;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Marks and reports attendance. A resident has at most one record per day: the check is done first for a clear
 * error, and the unique index catches two requests that race past the check.
 */
@Service
public class AttendanceService {

    private static final LocalDate EARLIEST = LocalDate.of(1970, 1, 1);

    public record Entry(String residentId, AttendanceStatus status, String remarks) {
    }

    public record BulkResult(List<AttendanceRecord> marked, List<String> alreadyMarked) {
    }

    public record MonthlyRow(String residentId, int present, int absent, int leave, int daysMarked,
                             double attendancePercent) {
    }

    private final AttendanceRepository records;
    private final Clock clock;

    public AttendanceService(AttendanceRepository records, Clock clock) {
        this.records = records;
        this.clock = clock;
    }

    public AttendanceRecord mark(String residentId, LocalDate date, AttendanceStatus status,
                                 String remarks, String actor) {
        requireNotFuture(date);
        String day = date.toString();
        if (records.existsByResidentIdAndDate(residentId, day)) {
            throw alreadyMarked(residentId, day);
        }
        try {
            return records.insert(new AttendanceRecord(residentId, day, status, actor, remarks, clock.instant()));
        } catch (DuplicateKeyException e) {
            throw alreadyMarked(residentId, day);
        }
    }

    /**
     * Marks several residents for one day. Each entry is saved on its own, so this is not all-or-nothing:
     * residents already marked are reported back and the rest are still saved.
     */
    public BulkResult markAll(LocalDate date, List<Entry> entries, String actor) {
        requireNotFuture(date);
        List<AttendanceRecord> marked = new ArrayList<>();
        List<String> alreadyMarked = new ArrayList<>();
        for (Entry entry : entries) {
            try {
                marked.add(mark(entry.residentId(), date, entry.status(), entry.remarks(), actor));
            } catch (BusinessException e) {
                if (e.getErrorCode() != ErrorCode.ATTENDANCE_ALREADY_MARKED) {
                    throw e;
                }
                alreadyMarked.add(entry.residentId());
            }
        }
        return new BulkResult(marked, alreadyMarked);
    }

    public List<AttendanceRecord> daily(LocalDate date) {
        return records.findByDate(date.toString());
    }

    public List<AttendanceRecord> history(String residentId, LocalDate from, LocalDate to) {
        LocalDate start = from == null ? EARLIEST : from;
        LocalDate end = to == null ? LocalDate.now(clock) : to;
        return records.findByResidentIdAndDateBetweenOrderByDateAsc(residentId, start.toString(), end.toString());
    }

    /**
     * Per-resident totals for a month. The percentage is present days over days marked, so a day nobody marked
     * does not count against the resident. Leave is counted separately and is not treated as present.
     */
    public List<MonthlyRow> monthlyReport(YearMonth month) {
        Map<String, int[]> counts = new TreeMap<>();
        for (AttendanceRecord record : records.findByDateBetween(month.atDay(1).toString(),
                month.atEndOfMonth().toString())) {
            int[] c = counts.computeIfAbsent(record.getResidentId(), k -> new int[3]);
            switch (record.getStatus()) {
                case PRESENT -> c[0]++;
                case ABSENT -> c[1]++;
                case LEAVE -> c[2]++;
            }
        }
        return counts.entrySet().stream().map(entry -> {
            int[] c = entry.getValue();
            int marked = c[0] + c[1] + c[2];
            double percent = marked == 0 ? 0.0 : Math.round(c[0] * 1000.0 / marked) / 10.0;
            return new MonthlyRow(entry.getKey(), c[0], c[1], c[2], marked, percent);
        }).toList();
    }

    private void requireNotFuture(LocalDate date) {
        if (date.isAfter(LocalDate.now(clock))) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Attendance cannot be marked for a future date");
        }
    }

    private static BusinessException alreadyMarked(String residentId, String day) {
        return new BusinessException(ErrorCode.ATTENDANCE_ALREADY_MARKED,
                "Attendance for resident " + residentId + " on " + day + " is already marked");
    }
}
