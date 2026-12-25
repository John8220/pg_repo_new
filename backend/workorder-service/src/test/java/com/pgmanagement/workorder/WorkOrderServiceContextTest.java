package com.pgmanagement.workorder;

import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.workorder.domain.WorkOrderRepository;
import com.pgmanagement.workorder.service.WorkOrderService;
import com.pgmanagement.workorder.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** Full application context. No MongoDB, Kafka or Eureka needed; the relay is switched off. */
@SpringBootTest
class WorkOrderServiceContextTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("pg.outbox.relay.enabled", () -> "false");
    }

    @Autowired
    private WorkOrderService workOrders;

    @Autowired
    private WorkOrderRepository orders;

    @Autowired
    private OutboxWriter outbox;

    @Test
    void contextStartsAndTheBeansAreWired() {
        assertThat(workOrders).isNotNull();
        assertThat(orders).isNotNull();
        assertThat(outbox).isNotNull();
    }
}
