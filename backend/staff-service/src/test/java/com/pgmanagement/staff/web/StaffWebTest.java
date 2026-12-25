package com.pgmanagement.staff.web;

import com.pgmanagement.common.security.JsonAuthErrors;
import com.pgmanagement.common.security.SecurityExceptionAdvice;
import com.pgmanagement.staff.config.StaffSecurityConfig;
import com.pgmanagement.staff.domain.Assignment;
import com.pgmanagement.staff.domain.AssignmentType;
import com.pgmanagement.staff.domain.StaffMember;
import com.pgmanagement.staff.domain.StaffRole;
import com.pgmanagement.staff.service.StaffService;
import com.pgmanagement.staff.support.TestKeys;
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

@WebMvcTest(controllers = StaffController.class)
@Import({StaffSecurityConfig.class, JsonAuthErrors.class, SecurityExceptionAdvice.class})
class StaffWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private StaffService staff;

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    private static String bearer(String subject, String role) {
        return "Bearer " + TestKeys.tokenFor(subject, List.of(role));
    }

    private static StaffMember member() {
        return StaffMember.create("user-1", "EMP-001", "Ravi", StaffRole.MAINTENANCE_STAFF, Instant.now());
    }

    @Test
    void maintenanceStaffCannotListStaff() throws Exception {
        mvc.perform(get("/api/staff").header("Authorization", bearer("tech-1", "MAINTENANCE_STAFF")))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerCannotCreateStaff() throws Exception {
        mvc.perform(post("/api/staff").header("Authorization", bearer("manager-1", "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"u-2\",\"employeeCode\":\"EMP-2\",\"name\":\"Asha\",\"role\":\"HOUSEKEEPING_STAFF\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCreatesStaffMember() throws Exception {
        when(staff.create(anyString(), anyString(), anyString(), any())).thenReturn(member());

        mvc.perform(post("/api/staff").header("Authorization", bearer("admin-1", "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"user-1\",\"employeeCode\":\"EMP-001\",\"name\":\"Ravi\",\"role\":\"MAINTENANCE_STAFF\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MAINTENANCE_STAFF"));
    }

    @Test
    void createRejectsAMissingEmployeeCode() throws Exception {
        mvc.perform(post("/api/staff").header("Authorization", bearer("admin-1", "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"user-1\",\"name\":\"Ravi\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void managerCanAssignWork() throws Exception {
        when(staff.assign(eq("s-1"), eq(AssignmentType.WORK_ORDER), eq("wo-1"), anyString()))
                .thenReturn(Assignment.open("s-1", AssignmentType.WORK_ORDER, "wo-1", "manager-1", Instant.now()));

        mvc.perform(post("/api/staff/s-1/assignments").header("Authorization", bearer("manager-1", "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"WORK_ORDER\",\"refId\":\"wo-1\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void managerCannotChangeRoles() throws Exception {
        mvc.perform(patch("/api/staff/s-1/role").header("Authorization", bearer("manager-1", "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }
}
