package com.pgmanagement.payment.service;

import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.payment.domain.RentInvoice;
import com.pgmanagement.payment.domain.RentPlan;
import com.pgmanagement.payment.domain.RentInvoiceRepository;
import com.pgmanagement.payment.events.PaymentEvents;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RentIssuerTest {

    private static final YearMonth DEC = YearMonth.of(2026, 12);
    private static final Instant NOW = Instant.parse("2026-12-01T00:10:00Z");

    private final RentInvoiceRepository invoices = mock(RentInvoiceRepository.class);
    private final OutboxWriter outbox = mock(OutboxWriter.class);
    private final RentIssuer issuer = new RentIssuer(invoices, outbox,
            Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));

    @Test
    void issuesAProratedInvoiceAndAnEventTogether() {
        RentPlan plan = new RentPlan("res-1", 300000, NOW);
        plan.startStay(LocalDate.of(2026, 12, 20), NOW);

        boolean issued = issuer.issue(plan, DEC);

        assertThat(issued).isTrue();
        ArgumentCaptor<RentInvoice> saved = ArgumentCaptor.forClass(RentInvoice.class);
        verify(invoices).insert(saved.capture());
        // 20 to 31 December is 12 of 31 days on 3,00,000 paise: 116129 paise.
        assertThat(saved.getValue().getAmountDueMinor()).isEqualTo(116129);
        assertThat(saved.getValue().getBillingMonth()).isEqualTo("2026-12");

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(outbox).write(eq(EventType.RENT_GENERATED), eq("res-1"), event.capture());
        assertThat(event.getValue()).isInstanceOf(PaymentEvents.RentGenerated.class);
        assertThat(((PaymentEvents.RentGenerated) event.getValue()).amountDueMinor()).isEqualTo(116129);
    }

    @Test
    void doesNotIssueASecondInvoiceForTheSameMonth() {
        RentPlan plan = new RentPlan("res-1", 300000, NOW);
        plan.startStay(LocalDate.of(2026, 11, 3), NOW);
        when(invoices.existsByResidentIdAndBillingMonth("res-1", "2026-12")).thenReturn(true);

        assertThat(issuer.issue(plan, DEC)).isFalse();
        verify(invoices, never()).insert(any(RentInvoice.class));
        verify(outbox, never()).write(any(), anyString(), any());
    }

    @Test
    void stayThatStartsAndEndsOnTheSameDayIsNotBilled() {
        RentPlan plan = new RentPlan("res-1", 300000, NOW);
        plan.startStay(LocalDate.of(2026, 12, 5), NOW);
        plan.endStay(LocalDate.of(2026, 12, 5), NOW);

        assertThat(issuer.issue(plan, DEC)).isFalse();
        verify(invoices, never()).insert(any(RentInvoice.class));
    }
}
