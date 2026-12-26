package com.pgmanagement.payment.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface PgSettingsRepository extends MongoRepository<PgSettings, String> {
}
