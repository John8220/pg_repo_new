package com.pgmanagement.attendance;

import com.pgmanagement.attendance.domain.AttendanceRepository;
import com.pgmanagement.attendance.service.AttendanceService;
import com.pgmanagement.attendance.support.TestKeys;
import com.pgmanagement.common.outbox.OutboxWriter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the whole application context. No MongoDB, Kafka or Eureka is needed: all three connect lazily, and
 * the relay is switched off so it does not poll.
 */
@SpringBootTest
class AttendanceServiceContextTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("pg.outbox.relay.enabled", () -> "false");
    }

    @Autowired
    private AttendanceService attendance;

    @Autowired
    private AttendanceRepository repository;

    @Autowired
    private OutboxWriter outboxWriter;

    @Test
    void contextStartsAndTheBeansAreWired() {
        assertThat(attendance).isNotNull();
        assertThat(repository).isNotNull();
        assertThat(outboxWriter).isNotNull();
    }
}
