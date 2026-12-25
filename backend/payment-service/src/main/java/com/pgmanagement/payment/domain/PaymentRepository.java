package com.pgmanagement.payment.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends MongoRepository<Payment, String> {

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    List<Payment> findByInvoiceIdOrderByReceivedAtAsc(String invoiceId);

    List<Payment> findByResidentIdOrderByReceivedAtDesc(String residentId);
}
