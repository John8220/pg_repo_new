package com.pgmanagement.attendance.web;

import com.pgmanagement.attendance.service.AttendanceService;
import com.pgmanagement.attendance.web.AttendanceDtos.BulkRequest;
import com.pgmanagement.attendance.web.AttendanceDtos.BulkResponse;
import com.pgmanagement.attendance.web.AttendanceDtos.MarkRequest;
import com.pgmanagement.attendance.web.AttendanceDtos.RecordResponse;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

@RestController
@RequestMapping("/api/attendance")
@Validated
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class AttendanceController {

    private final AttendanceService attendance;

    public AttendanceController(AttendanceService attendance) {
        this.attendance = attendance;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecordResponse mark(@Valid @RequestBody MarkRequest request, @AuthenticationPrincipal Jwt jwt) {
        return RecordResponse.from(attendance.mark(request.residentId(), request.date(), request.status(),
                request.remarks(), actor(jwt)));
    }

    @PostMapping("/bulk")
    public BulkResponse markAll(@Valid @RequestBody BulkRequest request, @AuthenticationPrincipal Jwt jwt) {
        List<AttendanceService.Entry> entries = request.entries().stream()
                .map(e -> new AttendanceService.Entry(e.residentId(), e.status(), e.remarks()))
                .toList();
        return BulkResponse.from(attendance.markAll(request.date(), entries, actor(jwt)));
    }

    @GetMapping
    public List<RecordResponse> history(@RequestParam String residentId,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return attendance.history(residentId, from, to).stream().map(RecordResponse::from).toList();
    }

    @GetMapping("/daily")
    public List<RecordResponse> daily(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return attendance.daily(date).stream().map(RecordResponse::from).toList();
    }

    @GetMapping("/report")
    public List<AttendanceService.MonthlyRow> report(@RequestParam String month) {
        return attendance.monthlyReport(parseMonth(month));
    }

    static YearMonth parseMonth(String month) {
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "month must be in the form yyyy-MM");
        }
    }

    private static String actor(Jwt jwt) {
        return jwt == null ? "system" : jwt.getSubject();
    }
}
