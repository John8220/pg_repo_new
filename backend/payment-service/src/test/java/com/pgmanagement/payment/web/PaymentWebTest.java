package com.pgmanagement.payment.web;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.security.JsonAuthErrors;
import com.pgmanagement.common.security.SecurityExceptionAdvice;
import com.pgmanagement.payment.config.PaymentSecurityConfig;
import com.pgmanagement.payment.domain.Payment;
import com.pgmanagement.payment.domain.PaymentMethod;
import com.pgmanagement.payment.service.PaymentService;
import com.pgmanagement.payment.service.RentService;
import com.pgmanagement.payment.support.TestKeys;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {PaymentController.class, RentController.class})
@Import({PaymentSecurityConfig.class, JsonAuthErrors.class, SecurityExceptionAdvice.class})
class PaymentWebTest {

    private static final String PAYMENT_BODY = """
            {"amountMinor":100000,"method":"UPI","reference":"UTR1","idempotencyKey":"key-1"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PaymentService payments;

    @MockitoBean
    private RentService rent;

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    private static String bearer(String role) {
        return "Bearer " + TestKeys.tokenFor("user-1", List.of(role));
    }

    private static Payment payment() {
        return new Payment("inv-1", "res-1", 100000, PaymentMethod.UPI, "UTR1", "RCT-20261210-ABCD1234",
                "key-1", Instant.parse("2026-12-10T06:00:00Z"), "user-1");
    }

    @Test
    void residentCannotReadInvoices() throws Exception {
        mvc.perform(get("/api/invoices").header("Authorization", bearer("RESIDENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void newPaymentIsCreatedWith201() throws Exception {
        when(payments.record(anyString(), any(Long.class), any(), any(), anyString(), anyString()))
                .thenReturn(new PaymentService.Recorded(payment(), false));

        mvc.perform(post("/api/invoices/inv-1/payments").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(PAYMENT_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value("1000.00"))
                .andExpect(jsonPath("$.receiptNo").value("RCT-20261210-ABCD1234"));
    }

    @Test
    void retriedPaymentReturns200WithTheOriginal() throws Exception {
        when(payments.record(anyString(), any(Long.class), any(), any(), anyString(), anyString()))
                .thenReturn(new PaymentService.Recorded(payment(), true));

        mvc.perform(post("/api/invoices/inv-1/payments").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(PAYMENT_BODY))
                .andExpect(status().isOk());
    }

    @Test
    void overpaymentIsRejectedWithItsCode() throws Exception {
        when(payments.record(anyString(), any(Long.class), any(), any(), anyString(), anyString()))
                .thenThrow(new BusinessException(ErrorCode.VALIDATION_FAILED, "exceeds the balance"));

        mvc.perform(post("/api/invoices/inv-1/payments").header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(PAYMENT_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void zeroMonthlyRentIsRejectedBeforeReachingTheService() throws Exception {
        mvc.perform(put("/api/rent/plans/res-1").header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"monthlyRentMinor\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}
