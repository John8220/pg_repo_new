package com.pgmanagement.payment.web;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.web.PageResponse;
import com.pgmanagement.payment.domain.InvoiceStatus;
import com.pgmanagement.payment.domain.RentInvoice;
import com.pgmanagement.payment.service.PaymentService;
import com.pgmanagement.payment.web.PaymentDtos.InvoiceResponse;
import com.pgmanagement.payment.web.PaymentDtos.PaymentResponse;
import com.pgmanagement.payment.web.PaymentDtos.ReceiptResponse;
import com.pgmanagement.payment.web.PaymentDtos.RecordPaymentRequest;
import com.pgmanagement.payment.web.PaymentDtos.SummaryResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Invoices, payments, receipts and the monthly summary. Managers and admins only. */
@RestController
@Validated
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class PaymentController {

    private static final int MAX_PAGE_SIZE = 100;

    private final PaymentService payments;

    public PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    @GetMapping("/api/invoices")
    public PageResponse<InvoiceResponse> invoices(@RequestParam(required = false) String residentId,
                                                  @RequestParam(required = false) String month,
                                                  @RequestParam(required = false) List<InvoiceStatus> status,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageResponse<RentInvoice> result =
                payments.list(residentId, month == null ? null : parseMonth(month).toString(), status,
                        Math.max(page, 0), safeSize);
        return PageResponse.of(result.content().stream().map(InvoiceResponse::from).toList(),
                result.page(), result.size(), result.totalElements());
    }

    /** Open balances and totals for one month. Use it for the Reports screen. */
    @GetMapping("/api/invoices/summary")
    public SummaryResponse summary(@RequestParam String month) {
        return SummaryResponse.from(payments.summary(parseMonth(month)));
    }

    @GetMapping("/api/invoices/{id}")
    public InvoiceResponse invoice(@PathVariable String id) {
        return InvoiceResponse.from(payments.invoice(id));
    }

    @GetMapping("/api/invoices/{id}/payments")
    public List<PaymentResponse> paymentsOfInvoice(@PathVariable String id) {
        return payments.paymentsOfInvoice(id).stream().map(PaymentResponse::from).toList();
    }

    /**
     * Records a payment. 201 for a new payment; 200 with the original if the idempotency key was already used,
     * so a retried request does not record money twice.
     */
    @PostMapping("/api/invoices/{id}/payments")
    public ResponseEntity<PaymentResponse> record(@PathVariable String id,
                                                  @Valid @RequestBody RecordPaymentRequest request,
                                                  @AuthenticationPrincipal Jwt jwt) {
        PaymentService.Recorded recorded = payments.record(id, request.amountMinor(), request.method(),
                request.reference(), request.idempotencyKey(), actor(jwt));
        HttpStatus status = recorded.replay() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(PaymentResponse.from(recorded.payment()));
    }

    @GetMapping("/api/residents/{residentId}/payments")
    public List<PaymentResponse> history(@PathVariable String residentId) {
        return payments.paymentsOfResident(residentId).stream().map(PaymentResponse::from).toList();
    }

    @GetMapping("/api/payments/{id}/receipt")
    public ReceiptResponse receipt(@PathVariable String id) {
        return ReceiptResponse.from(payments.receipt(id));
    }

    static YearMonth parseMonth(String month) {
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "month must be in the form yyyy-MM");
        }
    }

    private static String actor(Jwt jwt) {
        return jwt == null ? "system" : jwt.getSubject();
    }
}
