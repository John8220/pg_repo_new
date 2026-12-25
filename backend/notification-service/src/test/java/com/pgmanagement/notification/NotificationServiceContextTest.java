package com.pgmanagement.notification;

import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.notification.domain.NotificationRepository;
import com.pgmanagement.notification.service.NotificationService;
import com.pgmanagement.notification.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** Full application context. No MongoDB, Kafka, Eureka or mail server needed. */
@SpringBootTest
class NotificationServiceContextTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("pg.outbox.relay.enabled", () -> "false");
    }

    @Autowired
    private NotificationService notifications;

    @Autowired
    private NotificationRepository repository;

    @Autowired
    private OutboxWriter outbox;

    @Test
    void contextStartsAndTheBeansAreWired() {
        assertThat(notifications).isNotNull();
        assertThat(repository).isNotNull();
        assertThat(outbox).isNotNull();
    }
}
