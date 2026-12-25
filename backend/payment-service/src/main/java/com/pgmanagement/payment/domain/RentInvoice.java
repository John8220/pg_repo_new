package com.pgmanagement.payment.domain;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.YearMonth;

/**
 * One resident's rent for one billing month. Matches "rent_invoices" in payment_db.
 *
 * The balance is stored alongside the paid amount, and the status is always derived from them (see
 * recalculateStatus). The @Version field stops two payments from both applying to the same balance.
 */
@Document(collection = "rent_invoices")
public class RentInvoice {

    @Id
    private String id;

    private String residentId;
    private String billingMonth;
    private long amountDueMinor;
    private long amountPaidMinor;
    private long balanceMinor;
    private Instant dueDate;
    private InvoiceStatus status;
    private String description;

    @Version
    private Long version;

    private Instant createdAt;

    protected RentInvoice() {
        // for Spring Data
    }

    public static RentInvoice issue(String residentId, YearMonth month, long amountDueMinor, Instant dueDate,
                                    String description, Instant now) {
        if (amountDueMinor <= 0) {
            throw new IllegalArgumentException("an invoice must be for a positive amount");
        }
        RentInvoice invoice = new RentInvoice();
        invoice.residentId = residentId;
        invoice.billingMonth = month.toString();
        invoice.amountDueMinor = amountDueMinor;
        invoice.amountPaidMinor = 0L;
        invoice.balanceMinor = amountDueMinor;
        invoice.dueDate = dueDate;
        invoice.status = InvoiceStatus.PENDING;
        invoice.description = description;
        invoice.createdAt = now;
        return invoice;
    }

    /** Applies a payment. A partial payment is allowed; anything above the balance is refused. */
    public void recordPayment(long amountMinor) {
        if (amountMinor <= 0) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "The payment amount must be positive");
        }
        if (status == InvoiceStatus.PAID) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "This invoice is already paid");
        }
        if (amountMinor > balanceMinor) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "The payment of " + amountMinor + " paise exceeds the balance of " + balanceMinor + " paise");
        }
        this.amountPaidMinor += amountMinor;
        this.balanceMinor -= amountMinor;
        recalculateStatus();
    }

    /**
     * Lowers the amount due, used when a resident checks out mid-month. It never drops below what is already paid,
     * so money received is never reversed here (a refund is a separate, manual step).
     */
    public void adjustDue(long newAmountDueMinor) {
        this.amountDueMinor = Math.max(newAmountDueMinor, amountPaidMinor);
        this.balanceMinor = amountDueMinor - amountPaidMinor;
        recalculateStatus();
    }

    /** @return true if the invoice moved to OVERDUE now. Only open invoices can become overdue. */
    public boolean markOverdue() {
        if (status == InvoiceStatus.PENDING || status == InvoiceStatus.PARTIAL) {
            this.status = InvoiceStatus.OVERDUE;
            return true;
        }
        return false;
    }

    private void recalculateStatus() {
        if (balanceMinor == 0) {
            this.status = InvoiceStatus.PAID;
        } else if (status == InvoiceStatus.OVERDUE) {
            // An overdue invoice stays overdue until it is paid in full, even after a partial payment.
            this.status = InvoiceStatus.OVERDUE;
        } else {
            this.status = amountPaidMinor > 0 ? InvoiceStatus.PARTIAL : InvoiceStatus.PENDING;
        }
    }

    public String getId() {
        return id;
    }

    public String getResidentId() {
        return residentId;
    }

    public String getBillingMonth() {
        return billingMonth;
    }

    public long getAmountDueMinor() {
        return amountDueMinor;
    }

    public long getAmountPaidMinor() {
        return amountPaidMinor;
    }

    public long getBalanceMinor() {
        return balanceMinor;
    }

    public Instant getDueDate() {
        return dueDate;
    }

    public InvoiceStatus getStatus() {
        return status;
    }

    public String getDescription() {
        return description;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
