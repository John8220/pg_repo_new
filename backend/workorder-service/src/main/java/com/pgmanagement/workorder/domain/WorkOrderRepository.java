package com.pgmanagement.workorder.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;

public interface WorkOrderRepository extends MongoRepository<WorkOrder, String> {

    List<WorkOrder> findByCreatedAtBetween(Instant from, Instant to);
}
