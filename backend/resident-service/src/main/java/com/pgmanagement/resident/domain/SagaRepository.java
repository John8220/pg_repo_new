package com.pgmanagement.resident.domain;

import com.pgmanagement.resident.domain.SagaInstance.Status;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;

public interface SagaRepository extends MongoRepository<SagaInstance, String> {

    boolean existsByResidentIdAndStatus(String residentId, Status status);

    List<SagaInstance> findByStatusAndUpdatedAtBefore(Status status, Instant before);
}
