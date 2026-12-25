package com.pgmanagement.payment.service;

import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.payment.domain.InvoiceStatus;
import com.pgmanagement.payment.domain.Payment;
import com.pgmanagement.payment.domain.PaymentMethod;
import com.pgmanagement.payment.domain.RentInvoice;
import com.pgmanagement.payment.domain.PaymentRepository;
import com.pgmanagement.payment.domain.RentInvoiceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;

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

class PaymentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:00Z");

    private RentInvoiceRepository invoices;
    private PaymentRepository payments;
    private OutboxWriter outbox;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        invoices = mock(RentInvoiceRepository.class);
        payments = mock(PaymentRepository.class);
        outbox = mock(OutboxWriter.class);
        Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Kolkata"));
        service = new PaymentService(invoices, payments, outbox, mock(MongoTemplate.class), clock);
        when(invoices.save(any(RentInvoice.class))).thenAnswer(i -> i.getArgument(0));
        when(payments.insert(any(Payment.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static RentInvoice invoice(String id, long due) {
        RentInvoice invoice = RentInvoice.issue("res-1", YearMonth.of(2026, 12), due,
                Instant.parse("2026-12-05T00:00:00Z"), "Rent", NOW);
        org.springframework.test.util.ReflectionTestUtils.setField(invoice, "id", id);
        return invoice;
    }

    @Test
    void recordingAPartialPaymentUpdatesTheInvoiceAndPublishesAnEvent() {
        RentInvoice invoice = invoice("inv-1", 300000);
        when(invoices.findById("inv-1")).thenReturn(Optional.of(invoice));

        PaymentService.Recorded recorded = service.record("inv-1", 100000, PaymentMethod.UPI, "UTR123",
                "key-1", "manager-1");

        assertThat(recorded.replay()).isFalse();
        assertThat(recorded.payment().getAmountMinor()).isEqualTo(100000);
        assertThat(recorded.payment().getReceiptNo()).startsWith("RCT-20261210-");
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PARTIAL);
        verify(outbox).write(eq(EventType.PAYMENT_COMPLETED), eq("inv-1"), any());
    }

    @Test
    void retryWithTheSameKeyReturnsTheOriginalWithoutTouchingTheInvoice() {
        Payment original = new Payment("inv-1", "res-1", 100000, PaymentMethod.CASH, null, "RCT-1", "key-1", NOW, "m");
        when(payments.findByIdempotencyKey("key-1")).thenReturn(Optional.of(original));

        PaymentService.Recorded recorded = service.record("inv-1", 100000, PaymentMethod.CASH, null, "key-1", "m");

        assertThat(recorded.replay()).isTrue();
        assertThat(recorded.payment()).isSameAs(original);
        verify(invoices, never()).findById(anyString());
        verify(payments, never()).insert(any(Payment.class));
        verify(outbox, never()).write(any(), anyString(), any());
    }

    @Test
    void sameKeyForAnotherInvoiceIsRefused() {
        Payment original = new Payment("inv-OTHER", "res-1", 100, PaymentMethod.CASH, null, "RCT-1", "key-1", NOW, "m");
        when(payments.findByIdempotencyKey("key-1")).thenReturn(Optional.of(original));

        assertThatThrownBy(() -> service.record("inv-1", 100, PaymentMethod.CASH, null, "key-1", "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_RESOURCE));
    }

    @Test
    void overpaymentIsRefusedAndNothingIsSaved() {
        when(invoices.findById("inv-1")).thenReturn(Optional.of(invoice("inv-1", 1000)));

        assertThatThrownBy(() -> service.record("inv-1", 1001, PaymentMethod.CASH, null, "key-2", "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(payments, never()).insert(any(Payment.class));
        verify(outbox, never()).write(any(), anyString(), any());
    }

    @Test
    void unknownInvoiceIsNotFound() {
        when(invoices.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.record("missing", 100, PaymentMethod.CASH, null, "key-3", "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
    }

    @Test
    void overdueFlaggingPublishesOncePerInvoice() {
        RentInvoice due = invoice("inv-1", 300000);
        RentInvoice alreadyFlagged = invoice("inv-2", 300000);
        alreadyFlagged.markOverdue();
        when(invoices.findByStatusInAndDueDateBefore(any(), any())).thenReturn(List.of(due, alreadyFlagged));

        int flagged = service.markOverdue(NOW);

        assertThat(flagged).isEqualTo(1);
        assertThat(due.getStatus()).isEqualTo(InvoiceStatus.OVERDUE);
        verify(outbox).write(eq(EventType.PAYMENT_OVERDUE), eq("inv-1"), any());
        verify(outbox, never()).write(eq(EventType.PAYMENT_OVERDUE), eq("inv-2"), any());
    }

    @Test
    void summaryTotalsAndCountsTheMonth() {
        RentInvoice paid = invoice("inv-1", 1000);
        paid.recordPayment(1000);
        RentInvoice partial = invoice("inv-2", 2000);
        partial.recordPayment(500);
        when(invoices.findByBillingMonth("2026-12")).thenReturn(List.of(paid, partial));

        PaymentService.Summary summary = service.summary(YearMonth.of(2026, 12));

        assertThat(summary.totalDueMinor()).isEqualTo(3000);
        assertThat(summary.totalPaidMinor()).isEqualTo(1500);
        assertThat(summary.totalBalanceMinor()).isEqualTo(1500);
        assertThat(summary.countByStatus().get(InvoiceStatus.PAID)).isEqualTo(1L);
        assertThat(summary.countByStatus().get(InvoiceStatus.PARTIAL)).isEqualTo(1L);
        assertThat(summary.countByStatus().get(InvoiceStatus.OVERDUE)).isZero();
    }
}
