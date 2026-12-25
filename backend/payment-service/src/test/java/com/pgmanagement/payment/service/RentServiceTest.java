package com.pgmanagement.payment.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.payment.domain.RentInvoice;
import com.pgmanagement.payment.domain.RentPlan;
import com.pgmanagement.payment.domain.RentInvoiceRepository;
import com.pgmanagement.payment.domain.RentPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T00:10:00Z");
    private static final YearMonth DEC = YearMonth.of(2026, 12);

    private RentPlanRepository plans;
    private RentInvoiceRepository invoices;
    private RentIssuer issuer;
    private RentService service;

    @BeforeEach
    void setUp() {
        plans = mock(RentPlanRepository.class);
        invoices = mock(RentInvoiceRepository.class);
        issuer = mock(RentIssuer.class);
        Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Kolkata"));
        service = new RentService(plans, invoices, issuer, clock);
        when(plans.save(any(RentPlan.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void settingTheRentRejectsZero() {
        assertThatThrownBy(() -> service.setMonthlyRent("res-1", 0))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void checkInStartsTheStayAndIssuesTheMonthsInvoice() {
        RentPlan plan = new RentPlan("res-1", 300000, NOW);
        when(plans.findByResidentId("res-1")).thenReturn(Optional.of(plan));

        service.onCheckedIn("res-1", LocalDate.of(2026, 12, 20));

        assertThat(plan.getStartDate()).isEqualTo("2026-12-20");
        verify(issuer).issue(plan, DEC);
    }

    @Test
    void checkInWithoutAPlanIssuesNothing() {
        when(plans.findByResidentId("res-9")).thenReturn(Optional.empty());

        service.onCheckedIn("res-9", LocalDate.of(2026, 12, 20));

        verify(issuer, never()).issue(any(), any());
    }

    @Test
    void checkoutReducesTheCheckoutMonthsInvoiceToTheProratedAmount() {
        RentPlan plan = new RentPlan("res-1", 300000, NOW);
        plan.startStay(LocalDate.of(2026, 12, 1), NOW);
        when(plans.findByResidentId("res-1")).thenReturn(Optional.of(plan));
        RentInvoice full = RentInvoice.issue("res-1", DEC, 300000, Instant.parse("2026-12-05T00:00:00Z"),
                "Rent", NOW);
        when(invoices.findByResidentIdAndBillingMonth("res-1", "2026-12")).thenReturn(Optional.of(full));

        service.onCheckedOut("res-1", LocalDate.of(2026, 12, 11));

        // Dec 1 to Dec 10 is 10 of 31 days, which is 96774 paise.
        assertThat(full.getAmountDueMinor()).isEqualTo(96774);
        assertThat(plan.getEndDate()).isEqualTo("2026-12-11");
        verify(invoices).save(full);
    }

    @Test
    void generationCountsIssuedSkippedAndFailedPlans() {
        RentPlan issued = new RentPlan("res-1", 300000, NOW);
        issued.startStay(LocalDate.of(2026, 11, 3), NOW);
        RentPlan skipped = new RentPlan("res-2", 300000, NOW);
        skipped.startStay(LocalDate.of(2026, 11, 3), NOW);
        RentPlan failing = new RentPlan("res-3", 300000, NOW);
        failing.startStay(LocalDate.of(2026, 11, 3), NOW);
        RentPlan notYetIn = new RentPlan("res-4", 300000, NOW);
        notYetIn.startStay(LocalDate.of(2027, 2, 1), NOW);
        when(plans.findAll()).thenReturn(List.of(issued, skipped, failing, notYetIn));
        when(issuer.issue(issued, DEC)).thenReturn(true);
        when(issuer.issue(skipped, DEC)).thenReturn(false);
        when(issuer.issue(failing, DEC)).thenThrow(new IllegalStateException("db down"));

        RentService.Generation result = service.generateMonth(DEC);

        assertThat(result.generated()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        verify(issuer, never()).issue(eq(notYetIn), any());
    }
}
