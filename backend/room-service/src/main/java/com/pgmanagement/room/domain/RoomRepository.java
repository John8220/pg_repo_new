package com.pgmanagement.room.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface RoomRepository extends MongoRepository<Room, String> {

    boolean existsByCode(String code);

    List<Room> findByActiveTrue();

    List<Room> findByActiveTrueAndType(RoomType type);
}
