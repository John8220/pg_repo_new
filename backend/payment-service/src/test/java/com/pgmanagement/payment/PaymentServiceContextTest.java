package com.pgmanagement.payment;

import com.pgmanagement.common.idempotency.InboxProcessor;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.payment.messaging.ResidentEventListener;
import com.pgmanagement.payment.service.PaymentService;
import com.pgmanagement.payment.service.RentService;
import com.pgmanagement.payment.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the whole application context. No MongoDB, Kafka or Eureka is needed: all three connect lazily, the
 * relay is switched off, and the Kafka listener only connects once the broker is reachable.
 */
@SpringBootTest
class PaymentServiceContextTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("pg.outbox.relay.enabled", () -> "false");
    }

    @Autowired
    private PaymentService payments;

    @Autowired
    private RentService rent;

    @Autowired
    private InboxProcessor inbox;

    @Autowired
    private OutboxWriter outbox;

    @Autowired
    private ResidentEventListener listener;

    @Test
    void contextStartsAndEveryPaymentBeanIsWired() {
        assertThat(payments).isNotNull();
        assertThat(rent).isNotNull();
        assertThat(inbox).isNotNull();
        assertThat(outbox).isNotNull();
        assertThat(listener).isNotNull();
    }
}
