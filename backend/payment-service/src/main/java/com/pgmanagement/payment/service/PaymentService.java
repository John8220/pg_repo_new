package com.pgmanagement.payment.service;

import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.common.web.PageResponse;
import com.pgmanagement.payment.billing.RentCalculator;
import com.pgmanagement.payment.domain.InvoiceStatus;
import com.pgmanagement.payment.domain.Payment;
import com.pgmanagement.payment.domain.PaymentMethod;
import com.pgmanagement.payment.domain.RentInvoice;
import com.pgmanagement.payment.domain.PaymentRepository;
import com.pgmanagement.payment.domain.RentInvoiceRepository;
import com.pgmanagement.payment.events.PaymentEvents;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Recording payments, receipts, invoice queries, and marking invoices overdue. */
@Service
public class PaymentService {

    public record Recorded(Payment payment, boolean replay) {
    }

    public record Receipt(String receiptNo, String paymentId, String invoiceId, String residentId,
                          String billingMonth, long amountMinor, String amount, PaymentMethod method,
                          String reference, Instant receivedAt, InvoiceStatus invoiceStatus, long invoiceBalanceMinor) {
    }

    public record Summary(String month, long totalDueMinor, long totalPaidMinor, long totalBalanceMinor,
                          Map<InvoiceStatus, Long> countByStatus) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;

    private final RentInvoiceRepository invoices;
    private final PaymentRepository payments;
    private final OutboxWriter outbox;
    private final MongoTemplate mongo;
    private final Clock clock;

    public PaymentService(RentInvoiceRepository invoices, PaymentRepository payments, OutboxWriter outbox,
                          MongoTemplate mongo, Clock clock) {
        this.invoices = invoices;
        this.payments = payments;
        this.outbox = outbox;
        this.mongo = mongo;
        this.clock = clock;
    }

    /**
     * Records a payment against an invoice. Partial payments are allowed; overpayment is refused.
     *
     * Idempotent: a retry with the same idempotency key returns the original payment and changes nothing. That is
     * how a client can safely retry after a timeout. The key is also unique in the database.
     */
    @Transactional
    public Recorded record(String invoiceId, long amountMinor, PaymentMethod method, String reference,
                           String idempotencyKey, String actor) {
        Optional<Payment> earlier = payments.findByIdempotencyKey(idempotencyKey);
        if (earlier.isPresent()) {
            if (!earlier.get().getInvoiceId().equals(invoiceId)) {
                throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE,
                        "This idempotency key was already used for a different invoice");
            }
            return new Recorded(earlier.get(), true);
        }

        RentInvoice invoice = invoices.findById(invoiceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Invoice not found"));
        invoice.recordPayment(amountMinor);
        invoices.save(invoice);

        Instant now = clock.instant();
        Payment payment = new Payment(invoice.getId(), invoice.getResidentId(), amountMinor, method, reference,
                newReceiptNo(now), idempotencyKey, now, actor);
        try {
            payments.insert(payment);
        } catch (DuplicateKeyException e) {
            // Two requests with the same key raced past the lookup. The transaction rolls back, and the retry replays.
            throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION, "The payment was recorded by another request; retry");
        }

        outbox.write(EventType.PAYMENT_COMPLETED, invoice.getId(), new PaymentEvents.PaymentCompleted(
                payment.getId(), invoice.getId(), invoice.getResidentId(), amountMinor,
                invoice.getStatus().name()));
        return new Recorded(payment, false);
    }

    public Receipt receipt(String paymentId) {
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Payment not found"));
        RentInvoice invoice = invoices.findById(payment.getInvoiceId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Invoice not found"));
        return new Receipt(payment.getReceiptNo(), payment.getId(), invoice.getId(), invoice.getResidentId(),
                invoice.getBillingMonth(), payment.getAmountMinor(), RentCalculator.display(payment.getAmountMinor()),
                payment.getMethod(), payment.getReference(), payment.getReceivedAt(), invoice.getStatus(),
                invoice.getBalanceMinor());
    }

    public RentInvoice invoice(String invoiceId) {
        return invoices.findById(invoiceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Invoice not found"));
    }

    public List<Payment> paymentsOfInvoice(String invoiceId) {
        invoice(invoiceId);
        return payments.findByInvoiceIdOrderByReceivedAtAsc(invoiceId);
    }

    public List<Payment> paymentsOfResident(String residentId) {
        return payments.findByResidentIdOrderByReceivedAtDesc(residentId);
    }

    /** Invoices filtered by resident, month and status. Statuses are an OR: PENDING, PARTIAL and OVERDUE gives all open. */
    public PageResponse<RentInvoice> list(String residentId, String billingMonth,
                                          Collection<InvoiceStatus> statuses, int page, int size) {
        Criteria criteria = new Criteria();
        if (residentId != null) {
            criteria = criteria.and("residentId").is(residentId);
        }
        if (billingMonth != null) {
            criteria = criteria.and("billingMonth").is(billingMonth);
        }
        if (statuses != null && !statuses.isEmpty()) {
            criteria = criteria.and("status").in(statuses);
        }
        Query base = new Query(criteria);
        long total = mongo.count(base, RentInvoice.class);
        Query paged = new Query(criteria).with(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "billingMonth")));
        List<RentInvoice> content = mongo.find(paged, RentInvoice.class);
        return PageResponse.of(content, page, size, total);
    }

    public Summary summary(YearMonth month) {
        long due = 0;
        long paid = 0;
        long balance = 0;
        Map<InvoiceStatus, Long> counts = new EnumMap<>(InvoiceStatus.class);
        for (InvoiceStatus status : InvoiceStatus.values()) {
            counts.put(status, 0L);
        }
        for (RentInvoice invoice : invoices.findByBillingMonth(month.toString())) {
            due += invoice.getAmountDueMinor();
            paid += invoice.getAmountPaidMinor();
            balance += invoice.getBalanceMinor();
            counts.merge(invoice.getStatus(), 1L, Long::sum);
        }
        return new Summary(month.toString(), due, paid, balance, counts);
    }

    /**
     * Moves open invoices past their due date to OVERDUE, and publishes PaymentOverdue once for each.
     * Returns how many were flagged. Invoices already overdue are not touched again, so the event is not repeated.
     */
    @Transactional
    public int markOverdue(Instant now) {
        List<RentInvoice> due = invoices.findByStatusInAndDueDateBefore(
                List.of(InvoiceStatus.PENDING, InvoiceStatus.PARTIAL), now);
        int flagged = 0;
        for (RentInvoice invoice : due) {
            if (invoice.markOverdue()) {
                invoices.save(invoice);
                outbox.write(EventType.PAYMENT_OVERDUE, invoice.getId(), new PaymentEvents.PaymentOverdue(
                        invoice.getId(), invoice.getResidentId(), invoice.getBillingMonth(),
                        invoice.getBalanceMinor(), invoice.getDueDate()));
                flagged++;
            }
        }
        return flagged;
    }

    private String newReceiptNo(Instant now) {
        String day = now.atZone(clock.getZone()).toLocalDate().format(DAY);
        return "RCT-" + day + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
