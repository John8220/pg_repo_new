package com.pgmanagement.workorder.web;

import com.pgmanagement.common.security.JsonAuthErrors;
import com.pgmanagement.common.security.SecurityExceptionAdvice;
import com.pgmanagement.workorder.config.WorkOrderSecurityConfig;
import com.pgmanagement.workorder.domain.Category;
import com.pgmanagement.workorder.domain.Priority;
import com.pgmanagement.workorder.domain.WorkOrder;
import com.pgmanagement.workorder.service.WorkOrderService;
import com.pgmanagement.workorder.support.TestKeys;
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

@WebMvcTest(controllers = WorkOrderController.class)
@Import({WorkOrderSecurityConfig.class, JsonAuthErrors.class, SecurityExceptionAdvice.class})
class WorkOrderWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private WorkOrderService workOrders;

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    private static String bearer(String subject, String role) {
        return "Bearer " + TestKeys.tokenFor(subject, List.of(role));
    }

    private static WorkOrder order() {
        return WorkOrder.open("WO-20260110-ABC123", "res-1", "room-1", Category.PLUMBING, Priority.HIGH,
                "Leaking tap", null, "manager-1", Instant.now());
    }

    @Test
    void residentCannotSeeWorkOrders() throws Exception {
        mvc.perform(get("/api/work-orders").header("Authorization", bearer("u1", "RESIDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void residentCannotFileAWorkOrderYet() throws Exception {
        mvc.perform(post("/api/work-orders").header("Authorization", bearer("u1", "RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"residentId\":\"res-1\",\"roomId\":\"room-1\",\"category\":\"PLUMBING\","
                                + "\"priority\":\"HIGH\",\"title\":\"Leak\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerFilesAWorkOrder() throws Exception {
        when(workOrders.create(anyString(), anyString(), any(), any(), anyString(), any(), anyString()))
                .thenReturn(order());

        mvc.perform(post("/api/work-orders").header("Authorization", bearer("manager-1", "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"residentId\":\"res-1\",\"roomId\":\"room-1\",\"category\":\"PLUMBING\","
                                + "\"priority\":\"HIGH\",\"title\":\"Leaking tap\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.history[0].status").value("OPEN"));
    }

    @Test
    void createRejectsAMissingTitle() throws Exception {
        mvc.perform(post("/api/work-orders").header("Authorization", bearer("manager-1", "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"residentId\":\"res-1\",\"roomId\":\"room-1\",\"category\":\"PLUMBING\","
                                + "\"priority\":\"HIGH\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void maintenanceStaffCanStartWorkAsTechnician() throws Exception {
        when(workOrders.start(eq("wo-1"), eq("tech-1"), eq(false))).thenReturn(order());

        mvc.perform(patch("/api/work-orders/wo-1/start").header("Authorization", bearer("tech-1", "MAINTENANCE_STAFF")))
                .andExpect(status().isOk());
    }

    @Test
    void maintenanceStaffCannotAssignTechnicians() throws Exception {
        mvc.perform(patch("/api/work-orders/wo-1/assign").header("Authorization", bearer("tech-1", "MAINTENANCE_STAFF"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"technicianId\":\"tech-2\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void otherTechnicianIsForbiddenWithItsCode() throws Exception {
        when(workOrders.complete(anyString(), any(), anyString(), eq(false)))
                .thenThrow(new org.springframework.security.access.AccessDeniedException("not assigned"));

        mvc.perform(patch("/api/work-orders/wo-1/complete").header("Authorization", bearer("tech-9", "MAINTENANCE_STAFF"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"remarks\":\"done\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void reportEndsBeforeItStartsIsRejected() throws Exception {
        mvc.perform(get("/api/work-orders/report").header("Authorization", bearer("manager-1", "MANAGER"))
                        .param("from", "2026-02-01").param("to", "2026-01-01"))
                .andExpect(status().isBadRequest());
    }
}
