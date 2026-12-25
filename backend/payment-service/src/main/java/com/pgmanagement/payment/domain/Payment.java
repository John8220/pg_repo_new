package com.pgmanagement.payment.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * One payment against an invoice. Matches "payments" in payment_db. Never edited after it is recorded: a mistake is
 * corrected with a new entry, so the history stays complete.
 */
@Document(collection = "payments")
public class Payment {

    @Id
    private String id;

    private String invoiceId;
    private String residentId;
    private long amountMinor;
    private PaymentMethod method;
    private String reference;
    private String receiptNo;
    private String idempotencyKey;
    private Instant receivedAt;
    private String recordedBy;

    protected Payment() {
        // for Spring Data
    }

    public Payment(String invoiceId, String residentId, long amountMinor, PaymentMethod method, String reference,
                   String receiptNo, String idempotencyKey, Instant receivedAt, String recordedBy) {
        this.invoiceId = invoiceId;
        this.residentId = residentId;
        this.amountMinor = amountMinor;
        this.method = method;
        this.reference = reference;
        this.receiptNo = receiptNo;
        this.idempotencyKey = idempotencyKey;
        this.receivedAt = receivedAt;
        this.recordedBy = recordedBy;
    }

    public String getId() {
        return id;
    }

    public String getInvoiceId() {
        return invoiceId;
    }

    public String getResidentId() {
        return residentId;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public String getReference() {
        return reference;
    }

    public String getReceiptNo() {
        return receiptNo;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public String getRecordedBy() {
        return recordedBy;
    }
}
