package com.pgmanagement.common.outbox;

import com.pgmanagement.common.event.EventType;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.springframework.kafka.test.utils.KafkaTestUtils;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Runs the relay against a real (in-JVM) Kafka broker. Only the outbox repository is mocked. */
class OutboxRelayKafkaTest {

    private static EmbeddedKafkaBroker broker;

    @BeforeAll
    static void startBroker() throws Exception {
        broker = new EmbeddedKafkaKraftBroker(1, 1, EventType.Topics.ALL.toArray(String[]::new));
        broker.afterPropertiesSet();
    }

    @AfterAll
    static void stopBroker() {
        broker.destroy();
    }

    private static KafkaTemplate<String, String> template(String bootstrap, int maxBlockMs) {
        Map<String, Object> props = KafkaTestUtils.producerProps(broker);
        props.put(CommonClientConfigs.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        props.put(ProducerConfig.ACKS_CONFIG, "all");
        props.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, maxBlockMs);
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(props, new StringSerializer(), new StringSerializer()));
    }

    private static OutboxMessage message(EventType type, String key, String payload) {
        return OutboxMessage.pending(type, key, payload);
    }

    private static Consumer<String, String> consumerFor(String topic) {
        Map<String, Object> props = KafkaTestUtils.consumerProps("relay-test-" + UUID.randomUUID(), "false", broker);
        // consumerProps defaults to integer deserializers; the relay publishes strings.
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<String, String>(props).createConsumer();
        broker.consumeFromAnEmbeddedTopic(consumer, topic);
        return consumer;
    }

    @Test
    void pendingRowsArePublishedInOrderAndMarkedSent() {
        OutboxRepository outbox = mock(OutboxRepository.class);
        OutboxMessage first = message(EventType.RESIDENT_CHECKED_IN, "res-1", "{\"n\":1}");
        OutboxMessage second = message(EventType.RESIDENT_CHECKED_OUT, "res-1", "{\"n\":2}");
        when(outbox.findTop100ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING)).thenReturn(List.of(first, second));

        OutboxRelay relay = new OutboxRelay(outbox, template(broker.getBrokersAsString(), 5_000), 10, 10_000);
        int sent = relay.publishBatch();

        assertThat(sent).isEqualTo(2);
        assertThat(first.getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(second.getStatus()).isEqualTo(OutboxStatus.SENT);

        try (Consumer<String, String> consumer = consumerFor(EventType.Topics.RESIDENT)) {
            List<ConsumerRecord<String, String>> records = receive(consumer, 2);
            assertThat(records).extracting(ConsumerRecord::key).containsExactly("res-1", "res-1");
            assertThat(records).extracting(ConsumerRecord::value).containsExactly("{\"n\":1}", "{\"n\":2}");
        }
    }

    @Test
    void unreachableBrokerLeavesRowPendingAndStopsTheBatch() {
        OutboxRepository outbox = mock(OutboxRepository.class);
        OutboxMessage first = message(EventType.BED_ALLOCATED, "bed-1", "{}");
        OutboxMessage second = message(EventType.BED_RELEASED, "bed-2", "{}");
        when(outbox.findTop100ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING)).thenReturn(List.of(first, second));

        // Nothing listens on port 1, so every send fails after max.block.ms.
        OutboxRelay relay = new OutboxRelay(outbox, template("localhost:1", 500), 10, 3_000);
        int sent = relay.publishBatch();

        assertThat(sent).isZero();
        assertThat(first.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(first.getAttempts()).isEqualTo(1);
        // The second row was never attempted, so it cannot overtake the first one.
        assertThat(second.getAttempts()).isZero();
        verify(outbox, times(1)).save(first);
        verify(outbox, never()).save(second);
    }

    @Test
    void poisonRowIsMarkedFailedAndDoesNotBlockTheRest() {
        OutboxRepository outbox = mock(OutboxRepository.class);
        // An invalid topic name fails on every attempt, so this row is a permanent failure.
        OutboxMessage poison = OutboxMessage.pending(EventType.RENT_GENERATED, "inv-1", "{}");
        setTopic(poison, "bad topic name!");
        OutboxMessage healthy = message(EventType.BED_ALLOCATED, "bed-9", "{\"ok\":true}");
        when(outbox.findTop100ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING)).thenReturn(List.of(poison, healthy));

        OutboxRelay relay = new OutboxRelay(outbox, template(broker.getBrokersAsString(), 5_000), 1, 5_000);
        int sent = relay.publishBatch();

        assertThat(poison.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(healthy.getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(sent).isEqualTo(1);
    }

    @Test
    void emptyOutboxSendsNothing() {
        OutboxRepository outbox = mock(OutboxRepository.class);
        when(outbox.findTop100ByStatusOrderByCreatedAtAsc(any())).thenReturn(List.of());

        assertThat(new OutboxRelay(outbox, template(broker.getBrokersAsString(), 5_000), 10, 5_000).publishBatch())
                .isZero();
        verify(outbox, never()).save(any());
    }

    private static void setTopic(OutboxMessage message, String topic) {
        org.springframework.test.util.ReflectionTestUtils.setField(message, "topic", topic);
    }

    private static List<ConsumerRecord<String, String>> receive(Consumer<String, String> consumer, int expected) {
        List<ConsumerRecord<String, String>> received = new java.util.ArrayList<>();
        long deadline = System.currentTimeMillis() + Duration.ofSeconds(20).toMillis();
        while (received.size() < expected && System.currentTimeMillis() < deadline) {
            consumer.poll(Duration.ofMillis(200)).forEach(received::add);
        }
        assertThat(received).hasSize(expected);
        return received;
    }
}
