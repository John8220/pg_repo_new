package com.pgmanagement.common.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.pgmanagement.common.event.EventType;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.SerializationException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Listener failure policy shared by every consumer.
 *
 * A listener that throws is retried three times, one second apart. If it still fails, the record is copied to
 * the topic's ".DLT" topic and the consumer moves on, so one bad message cannot block a partition.
 * Messages that can never parse are sent to the dead-letter topic at once.
 *
 * Spring Boot picks up the DefaultErrorHandler bean for every listener container.
 */
@Configuration
public class KafkaErrorHandlingConfig {

    static final long RETRY_INTERVAL_MS = 1_000L;
    static final long RETRY_COUNT = 3L;

    @Bean
    DefaultErrorHandler pgErrorHandler(KafkaTemplate<String, String> kafka) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, ex) -> new TopicPartition(EventType.Topics.deadLetterOf(record.topic()), -1));

        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(RETRY_INTERVAL_MS, RETRY_COUNT));
        handler.addNotRetryableExceptions(SerializationException.class, JsonProcessingException.class);
        return handler;
    }
}
