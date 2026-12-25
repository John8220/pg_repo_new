package com.pgmanagement.staff;

import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.staff.domain.StaffMemberRepository;
import com.pgmanagement.staff.service.StaffService;
import com.pgmanagement.staff.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** Full application context. No MongoDB, Kafka or Eureka needed; the relay is switched off. */
@SpringBootTest
class StaffServiceContextTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("pg.outbox.relay.enabled", () -> "false");
    }

    @Autowired
    private StaffService staff;

    @Autowired
    private StaffMemberRepository members;

    @Autowired
    private OutboxWriter outbox;

    @Test
    void contextStartsAndTheBeansAreWired() {
        assertThat(staff).isNotNull();
        assertThat(members).isNotNull();
        assertThat(outbox).isNotNull();
    }
}
