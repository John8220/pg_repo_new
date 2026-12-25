package com.pgmanagement.resident.web;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.security.JsonAuthErrors;
import com.pgmanagement.common.security.SecurityExceptionAdvice;
import com.pgmanagement.resident.config.ResidentSecurityConfig;
import com.pgmanagement.resident.domain.IdProofType;
import com.pgmanagement.resident.domain.Resident;
import com.pgmanagement.resident.service.CheckInService;
import com.pgmanagement.resident.service.CheckOutService;
import com.pgmanagement.resident.service.ResidentService;
import com.pgmanagement.resident.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ResidentController.class)
@Import({ResidentSecurityConfig.class, JsonAuthErrors.class, SecurityExceptionAdvice.class})
class ResidentWebTest {

    private static final String REGISTER_BODY = """
            {"firstName":"Asha","lastName":"Rao","phone":"+91 98450 00000",
             "idProofType":"AADHAAR","idNumber":"123412341234"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ResidentService residents;

    @MockitoBean
    private CheckInService checkIns;

    @MockitoBean
    private CheckOutService checkOuts;

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    private static String bearer(String role) {
        return "Bearer " + TestKeys.tokenFor("user-1", List.of(role));
    }

    private static Resident resident(String id) {
        Resident r = new Resident("Asha", "Rao", "+91 98450 00000", null,
                IdProofType.AADHAAR, "XXXXXXXX1234", null, null);
        ReflectionTestUtils.setField(r, "id", id);
        return r;
    }

    @Test
    void everyEndpointNeedsAToken() throws Exception {
        mvc.perform(get("/api/residents/r1")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void residentRoleCannotUseTheResidentDesk() throws Exception {
        mvc.perform(get("/api/residents").header("Authorization", bearer("RESIDENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void managerRegistersAResidentAndOnlyTheMaskedIdComesBack() throws Exception {
        when(residents.register(any(), any(), anyString(), anyString())).thenReturn(resident("r1"));

        mvc.perform(post("/api/residents").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("r1"))
                .andExpect(jsonPath("$.idNumberMasked").value("XXXXXXXX1234"))
                .andExpect(jsonPath("$.status").value("REGISTERED"))
                .andExpect(jsonPath("$.idNumber").doesNotExist());
    }

    @Test
    void invalidRegistrationListsTheFieldsAtFault() throws Exception {
        mvc.perform(post("/api/residents").header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastName\":\"Rao\",\"idProofType\":\"AADHAAR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void checkInReturnsTheResidentWhenTheWorkflowSucceeds() throws Exception {
        Resident checkedIn = resident("r1");
        checkedIn.checkIn("room-1", "bed-1", LocalDate.now());
        when(checkIns.checkIn(eq("r1"), eq("bed-1"), isNull(), anyString())).thenReturn(checkedIn);

        mvc.perform(post("/api/residents/r1/check-in").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bedId\":\"bed-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKED_IN"))
                .andExpect(jsonPath("$.bedId").value("bed-1"));
    }

    @Test
    void roomRefusalReachesTheClientWithItsCode() throws Exception {
        when(checkIns.checkIn(anyString(), anyString(), any(), anyString()))
                .thenThrow(new BusinessException(ErrorCode.BED_ALREADY_ALLOCATED, "The bed is already occupied"));

        mvc.perform(post("/api/residents/r1/check-in").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bedId\":\"bed-1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BED_ALREADY_ALLOCATED"));
    }

    @Test
    void checkOutWithoutABodyDefaultsToToday() throws Exception {
        Resident out = resident("r1");
        when(checkOuts.checkOut(eq("r1"), isNull(), anyString())).thenReturn(out);

        mvc.perform(post("/api/residents/r1/check-out").header("Authorization", bearer("ADMIN")))
                .andExpect(status().isOk());
    }
}
