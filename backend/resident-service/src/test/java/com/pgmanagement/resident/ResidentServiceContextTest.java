package com.pgmanagement.resident;

import com.pgmanagement.common.idempotency.InboxProcessor;
import com.pgmanagement.common.outbox.OutboxRepository;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.resident.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the whole application context, which the slice tests do not. This catches wiring mistakes such as a
 * repository in pg-common that no Mongo repository scan covers. No MongoDB, Kafka or Eureka is needed:
 * all three connect lazily, and the relay is switched off so it does not poll.
 */
@SpringBootTest
class ResidentServiceContextTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("pg.outbox.relay.enabled", () -> "false");
    }

    @Autowired
    private OutboxWriter outboxWriter;

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private InboxProcessor inboxProcessor;

    @Test
    void contextStartsAndTheMessagingBeansAreWired() {
        assertThat(outboxWriter).isNotNull();
        assertThat(outboxRepository).isNotNull();
        assertThat(inboxProcessor).isNotNull();
    }
}
