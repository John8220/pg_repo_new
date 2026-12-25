package com.pgmanagement.housekeeping.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;

public interface CleaningTaskRepository extends MongoRepository<CleaningTask, String> {

    boolean existsByActiveRoomKey(String activeRoomKey);

    List<CleaningTask> findByScheduledForBetween(Instant from, Instant to);
}
