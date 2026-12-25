package com.pgmanagement.notification.web;

import com.pgmanagement.common.security.JsonAuthErrors;
import com.pgmanagement.common.security.SecurityExceptionAdvice;
import com.pgmanagement.notification.config.NotificationSecurityConfig;
import com.pgmanagement.notification.service.NotificationService;
import com.pgmanagement.notification.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = NotificationController.class)
@Import({NotificationSecurityConfig.class, JsonAuthErrors.class, SecurityExceptionAdvice.class})
class NotificationWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private NotificationService notifications;

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    private static String bearer(String subject, String role) {
        return "Bearer " + TestKeys.tokenFor(subject, List.of(role));
    }

    @Test
    void residentCannotReadTheNotificationLog() throws Exception {
        mvc.perform(get("/api/notifications").header("Authorization", bearer("u1", "RESIDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerCanReadTheLog() throws Exception {
        when(notifications.recent(null)).thenReturn(List.of());

        mvc.perform(get("/api/notifications").header("Authorization", bearer("m1", "MANAGER")))
                .andExpect(status().isOk());
    }

    @Test
    void managerCannotRetry() throws Exception {
        mvc.perform(post("/api/notifications/n-1/retry").header("Authorization", bearer("m1", "MANAGER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanRetry() throws Exception {
        when(notifications.retry(any())).thenThrow(new com.pgmanagement.common.exception.BusinessException(
                com.pgmanagement.common.exception.ErrorCode.RESOURCE_NOT_FOUND, "Notification not found"));

        mvc.perform(post("/api/notifications/n-1/retry").header("Authorization", bearer("a1", "ADMIN")))
                .andExpect(status().isNotFound());
    }
}
