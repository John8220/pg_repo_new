package com.pgmanagement.housekeeping;

import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.housekeeping.domain.CleaningTaskRepository;
import com.pgmanagement.housekeeping.service.HousekeepingService;
import com.pgmanagement.housekeeping.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** Full application context. No MongoDB, Kafka or Eureka needed; the relay is switched off. */
@SpringBootTest
class HousekeepingServiceContextTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("pg.outbox.relay.enabled", () -> "false");
    }

    @Autowired
    private HousekeepingService housekeeping;

    @Autowired
    private CleaningTaskRepository tasks;

    @Autowired
    private OutboxWriter outbox;

    @Test
    void contextStartsAndTheBeansAreWired() {
        assertThat(housekeeping).isNotNull();
        assertThat(tasks).isNotNull();
        assertThat(outbox).isNotNull();
    }
}
