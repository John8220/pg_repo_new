package com.pgmanagement.payment.domain;

public enum InvoiceStatus {
    /** Issued, nothing paid yet. */
    PENDING,
    /** Partly paid, balance still open. */
    PARTIAL,
    /** Balance is zero. */
    PAID,
    /** Past the due date with a balance still open. */
    OVERDUE
}
