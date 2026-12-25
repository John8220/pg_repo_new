package com.pgmanagement.attendance.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface AttendanceRepository extends MongoRepository<AttendanceRecord, String> {

    boolean existsByResidentIdAndDate(String residentId, String date);

    List<AttendanceRecord> findByDate(String date);

    List<AttendanceRecord> findByResidentIdAndDateBetweenOrderByDateAsc(String residentId, String from, String to);

    List<AttendanceRecord> findByDateBetween(String from, String to);
}
