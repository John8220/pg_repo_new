package com.pgmanagement.payment.web;

import com.pgmanagement.payment.billing.RentCalculator;
import com.pgmanagement.payment.domain.InvoiceStatus;
import com.pgmanagement.payment.domain.Payment;
import com.pgmanagement.payment.domain.PaymentMethod;
import com.pgmanagement.payment.domain.RentInvoice;
import com.pgmanagement.payment.domain.RentPlan;
import com.pgmanagement.payment.service.PaymentService;
import com.pgmanagement.payment.service.RentService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/** Request and response shapes. Amounts are paise (minor units) with a display string beside them. */
public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record RecordPaymentRequest(
            @Positive long amountMinor,
            @NotNull PaymentMethod method,
            @Size(max = 100) String reference,
            @NotBlank @Size(max = 100) String idempotencyKey) {
    }

    public record RentPlanRequest(@Positive long monthlyRentMinor) {
    }

    public record GenerateRequest(@NotBlank String month) {
    }

    public record InvoiceResponse(String id, String residentId, String billingMonth, long amountDueMinor,
                                  long amountPaidMinor, long balanceMinor, String balance, Instant dueDate,
                                  InvoiceStatus status, String description) {

        public static InvoiceResponse from(RentInvoice i) {
            return new InvoiceResponse(i.getId(), i.getResidentId(), i.getBillingMonth(), i.getAmountDueMinor(),
                    i.getAmountPaidMinor(), i.getBalanceMinor(), RentCalculator.display(i.getBalanceMinor()),
                    i.getDueDate(), i.getStatus(), i.getDescription());
        }
    }

    public record PaymentResponse(String id, String invoiceId, String residentId, long amountMinor, String amount,
                                  PaymentMethod method, String reference, String receiptNo, Instant receivedAt,
                                  String recordedBy) {

        public static PaymentResponse from(Payment p) {
            return new PaymentResponse(p.getId(), p.getInvoiceId(), p.getResidentId(), p.getAmountMinor(),
                    RentCalculator.display(p.getAmountMinor()), p.getMethod(), p.getReference(), p.getReceiptNo(),
                    p.getReceivedAt(), p.getRecordedBy());
        }
    }

    public record ReceiptResponse(String receiptNo, String paymentId, String invoiceId, String residentId,
                                  String billingMonth, long amountMinor, String amount, PaymentMethod method,
                                  String reference, Instant receivedAt, InvoiceStatus invoiceStatus,
                                  long invoiceBalanceMinor) {

        public static ReceiptResponse from(PaymentService.Receipt r) {
            return new ReceiptResponse(r.receiptNo(), r.paymentId(), r.invoiceId(), r.residentId(),
                    r.billingMonth(), r.amountMinor(), r.amount(), r.method(), r.reference(), r.receivedAt(),
                    r.invoiceStatus(), r.invoiceBalanceMinor());
        }
    }

    public record SummaryResponse(String month, long totalDueMinor, long totalPaidMinor, long totalBalanceMinor,
                                  Map<InvoiceStatus, Long> countByStatus) {

        public static SummaryResponse from(PaymentService.Summary s) {
            return new SummaryResponse(s.month(), s.totalDueMinor(), s.totalPaidMinor(), s.totalBalanceMinor(),
                    s.countByStatus());
        }
    }

    public record RentPlanResponse(String residentId, long monthlyRentMinor, String monthlyRent,
                                   LocalDate startDate, LocalDate endDate) {

        public static RentPlanResponse from(RentPlan p) {
            return new RentPlanResponse(p.getResidentId(), p.getMonthlyRentMinor(),
                    RentCalculator.display(p.getMonthlyRentMinor()), p.start(), p.end());
        }
    }

    public record GenerationResponse(String month, int generated, int skipped, int failed) {

        public static GenerationResponse from(RentService.Generation g) {
            return new GenerationResponse(g.month(), g.generated(), g.skipped(), g.failed());
        }
    }
}
