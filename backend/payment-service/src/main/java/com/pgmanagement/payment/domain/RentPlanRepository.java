package com.pgmanagement.payment.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface RentPlanRepository extends MongoRepository<RentPlan, String> {

    Optional<RentPlan> findByResidentId(String residentId);
}
