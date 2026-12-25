package com.pgmanagement.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

/**
 * Turns on Mongo repository scanning for every service.
 *
 * Declaring @EnableMongoRepositories switches off Spring Boot's default scan of the application package, and that
 * default is what found the service's own repositories. So this scans the whole com.pgmanagement root, which
 * covers the services' repositories and the outbox and idempotency repositories in pg-common. Each service's
 * classpath holds only its own repositories plus pg-common's, so nothing extra is registered.
 */
@Configuration
@EnableMongoRepositories(basePackages = "com.pgmanagement")
public class MessagingRepositoriesConfig {
}
