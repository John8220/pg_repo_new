package com.pgmanagement.staff.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface AssignmentRepository extends MongoRepository<Assignment, String> {

    Optional<Assignment> findFirstByRefIdAndUnassignedAtIsNull(String refId);

    List<Assignment> findByStaffIdAndUnassignedAtIsNull(String staffId);

    boolean existsByStaffIdAndUnassignedAtIsNull(String staffId);

    Page<Assignment> findByStaffIdOrderByAssignedAtDesc(String staffId, Pageable pageable);
}
