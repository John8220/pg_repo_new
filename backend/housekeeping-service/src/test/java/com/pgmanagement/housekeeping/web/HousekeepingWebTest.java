package com.pgmanagement.housekeeping.web;

import com.pgmanagement.common.security.JsonAuthErrors;
import com.pgmanagement.common.security.SecurityExceptionAdvice;
import com.pgmanagement.housekeeping.config.HousekeepingSecurityConfig;
import com.pgmanagement.housekeeping.domain.CleaningTask;
import com.pgmanagement.housekeeping.domain.Priority;
import com.pgmanagement.housekeeping.service.HousekeepingService;
import com.pgmanagement.housekeeping.support.TestKeys;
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
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = HousekeepingController.class)
@Import({HousekeepingSecurityConfig.class, JsonAuthErrors.class, SecurityExceptionAdvice.class})
class HousekeepingWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private HousekeepingService housekeeping;

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    private static String bearer(String subject, String role) {
        return "Bearer " + TestKeys.tokenFor(subject, List.of(role));
    }

    private static CleaningTask task() {
        CleaningTask task = CleaningTask.create("room-1", "A101", Priority.HIGH, Instant.now(), "m", Instant.now());
        task.assign("staff-1");
        return task;
    }

    @Test
    void residentCannotSeeCleaningTasks() throws Exception {
        mvc.perform(get("/api/cleaning-tasks").header("Authorization", bearer("u1", "RESIDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void housekeepingStaffCanCompleteTheirTask() throws Exception {
        when(housekeeping.complete(eq("t-1"), any(), eq("staff-1"), eq(false))).thenReturn(task());

        mvc.perform(patch("/api/cleaning-tasks/t-1/complete").header("Authorization", bearer("staff-1", "HOUSEKEEPING_STAFF"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"remarks\":\"done\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomCode").value("A101"));
    }

    @Test
    void housekeepingStaffCannotCreateTasks() throws Exception {
        mvc.perform(post("/api/cleaning-tasks").header("Authorization", bearer("staff-1", "HOUSEKEEPING_STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\":\"room-1\",\"priority\":\"HIGH\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void wrongStaffMemberIsForbiddenWithItsCode() throws Exception {
        when(housekeeping.start(anyString(), anyString(), eq(false)))
                .thenThrow(new org.springframework.security.access.AccessDeniedException("not yours"));

        mvc.perform(patch("/api/cleaning-tasks/t-1/start").header("Authorization", bearer("staff-9", "HOUSEKEEPING_STAFF")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
}
