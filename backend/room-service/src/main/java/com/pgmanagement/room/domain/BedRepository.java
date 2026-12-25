package com.pgmanagement.room.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface BedRepository extends MongoRepository<Bed, String> {

    List<Bed> findByRoomIdOrderByBedNumberAsc(String roomId);

    long countByRoomIdAndStatus(String roomId, BedStatus status);

    List<Bed> findByStatusAndRoomIdIn(BedStatus status, Collection<String> roomIds);
}
