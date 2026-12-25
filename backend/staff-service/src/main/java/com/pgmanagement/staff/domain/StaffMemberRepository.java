package com.pgmanagement.staff.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface StaffMemberRepository extends MongoRepository<StaffMember, String> {
}
