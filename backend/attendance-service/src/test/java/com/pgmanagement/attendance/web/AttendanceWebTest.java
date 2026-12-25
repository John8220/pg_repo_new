package com.pgmanagement.attendance.web;

import com.pgmanagement.attendance.config.AttendanceSecurityConfig;
import com.pgmanagement.attendance.domain.AttendanceRecord;
import com.pgmanagement.attendance.domain.AttendanceStatus;
import com.pgmanagement.attendance.service.AttendanceService;
import com.pgmanagement.attendance.support.TestKeys;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.security.JsonAuthErrors;
import com.pgmanagement.common.security.SecurityExceptionAdvice;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AttendanceController.class)
@Import({AttendanceSecurityConfig.class, JsonAuthErrors.class, SecurityExceptionAdvice.class})
class AttendanceWebTest {

    private static final String MARK_BODY =
            "{\"residentId\":\"res-1\",\"date\":\"2026-12-25\",\"status\":\"PRESENT\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AttendanceService attendance;

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    private static String bearer(String role) {
        return "Bearer " + TestKeys.tokenFor("user-1", List.of(role));
    }

    @Test
    void residentCannotMarkAttendance() throws Exception {
        mvc.perform(post("/api/attendance").header("Authorization", bearer("RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(MARK_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void managerMarksAttendanceAndGetsTheRecordBack() throws Exception {
        AttendanceRecord saved = new AttendanceRecord("res-1", "2026-12-25", AttendanceStatus.PRESENT,
                "user-1", null, Instant.parse("2026-12-25T04:30:00Z"));
        when(attendance.mark(anyString(), any(LocalDate.class), any(), any(), anyString())).thenReturn(saved);

        mvc.perform(post("/api/attendance").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(MARK_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.date").value("2026-12-25"));
    }

    @Test
    void duplicateMarkIsAConflictWithItsCode() throws Exception {
        when(attendance.mark(anyString(), any(LocalDate.class), any(), any(), anyString()))
                .thenThrow(new BusinessException(ErrorCode.ATTENDANCE_ALREADY_MARKED, "already marked"));

        mvc.perform(post("/api/attendance").header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(MARK_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ATTENDANCE_ALREADY_MARKED"));
    }

    @Test
    void badMonthIsAValidationError() throws Exception {
        mvc.perform(get("/api/attendance/report").param("month", "December").header("Authorization", bearer("MANAGER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}
