package com.pgmanagement.room.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface BedAllocationRepository extends MongoRepository<BedAllocation, String> {

    Optional<BedAllocation> findFirstByBedIdAndStatus(String bedId, AllocationStatus status);

    Optional<BedAllocation> findFirstByResidentIdAndStatus(String residentId, AllocationStatus status);
}
