package com.pgmanagement.payment.domain;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RentInvoiceTest {

    private static RentInvoice invoice(long due) {
        return RentInvoice.issue("res-1", YearMonth.of(2026, 12), due, Instant.parse("2026-12-05T00:00:00Z"),
                "Rent", Instant.parse("2026-12-01T00:00:00Z"));
    }

    private static ErrorCode codeOf(Runnable action) {
        try {
            action.run();
        } catch (BusinessException e) {
            return e.getErrorCode();
        }
        throw new AssertionError("expected a BusinessException");
    }

    @Test
    void newInvoiceIsPendingWithTheWholeBalanceOpen() {
        RentInvoice i = invoice(300000);

        assertThat(i.getStatus()).isEqualTo(InvoiceStatus.PENDING);
        assertThat(i.getBalanceMinor()).isEqualTo(300000);
        assertThat(i.getBillingMonth()).isEqualTo("2026-12");
    }

    @Test
    void partialPaymentLeavesAPartialInvoiceAndFullPaymentClosesIt() {
        RentInvoice i = invoice(300000);

        i.recordPayment(100000);
        assertThat(i.getStatus()).isEqualTo(InvoiceStatus.PARTIAL);
        assertThat(i.getBalanceMinor()).isEqualTo(200000);

        i.recordPayment(200000);
        assertThat(i.getStatus()).isEqualTo(InvoiceStatus.PAID);
        assertThat(i.getBalanceMinor()).isZero();
        assertThat(i.getAmountPaidMinor()).isEqualTo(300000);
    }

    @Test
    void overpaymentIsRefused() {
        RentInvoice i = invoice(300000);

        assertThat(codeOf(() -> i.recordPayment(300001))).isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThat(i.getBalanceMinor()).isEqualTo(300000);
    }

    @Test
    void paymentOnAPaidInvoiceIsRefused() {
        RentInvoice i = invoice(1000);
        i.recordPayment(1000);

        assertThat(codeOf(() -> i.recordPayment(1))).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
    }

    @Test
    void zeroOrNegativePaymentIsRefused() {
        assertThat(codeOf(() -> invoice(1000).recordPayment(0))).isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void overdueInvoiceStaysOverdueUntilPaidInFull() {
        RentInvoice i = invoice(300000);
        i.recordPayment(100000);
        assertThat(i.markOverdue()).isTrue();

        i.recordPayment(50000);
        assertThat(i.getStatus()).isEqualTo(InvoiceStatus.OVERDUE);

        i.recordPayment(150000);
        assertThat(i.getStatus()).isEqualTo(InvoiceStatus.PAID);
    }

    @Test
    void paidInvoiceCannotBecomeOverdue() {
        RentInvoice i = invoice(1000);
        i.recordPayment(1000);

        assertThat(i.markOverdue()).isFalse();
        assertThat(i.getStatus()).isEqualTo(InvoiceStatus.PAID);
    }

    @Test
    void checkoutAdjustmentLowersTheDueButNeverBelowWhatIsPaid() {
        RentInvoice i = invoice(300000);
        i.recordPayment(120000);

        i.adjustDue(96774);
        assertThat(i.getAmountDueMinor()).isEqualTo(120000);
        assertThat(i.getBalanceMinor()).isZero();
        assertThat(i.getStatus()).isEqualTo(InvoiceStatus.PAID);
    }

    @Test
    void checkoutAdjustmentReducesTheBalance() {
        RentInvoice i = invoice(300000);

        i.adjustDue(96774);
        assertThat(i.getAmountDueMinor()).isEqualTo(96774);
        assertThat(i.getBalanceMinor()).isEqualTo(96774);
        assertThat(i.getStatus()).isEqualTo(InvoiceStatus.PENDING);
    }
}
