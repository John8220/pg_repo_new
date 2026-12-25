package com.pgmanagement.payment.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RentInvoiceRepository extends MongoRepository<RentInvoice, String> {

    boolean existsByResidentIdAndBillingMonth(String residentId, String billingMonth);

    Optional<RentInvoice> findByResidentIdAndBillingMonth(String residentId, String billingMonth);

    List<RentInvoice> findByBillingMonth(String billingMonth);

    List<RentInvoice> findByStatusInAndDueDateBefore(Collection<InvoiceStatus> statuses, Instant before);
}
