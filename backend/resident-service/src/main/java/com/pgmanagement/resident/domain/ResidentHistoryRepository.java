package com.pgmanagement.resident.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ResidentHistoryRepository extends MongoRepository<ResidentHistory, String> {

    List<ResidentHistory> findByResidentIdOrderByAtDesc(String residentId);
}
