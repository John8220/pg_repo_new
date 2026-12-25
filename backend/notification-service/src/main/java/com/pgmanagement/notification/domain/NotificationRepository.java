package com.pgmanagement.notification.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends MongoRepository<Notification, String> {

    Optional<Notification> findByEventIdAndTemplate(String eventId, String template);

    List<Notification> findTop50ByOrderByCreatedAtDesc();

    List<Notification> findTop50ByStatusOrderByCreatedAtDesc(NotificationStatus status);
}
