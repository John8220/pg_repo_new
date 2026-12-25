package com.pgmanagement.common.kafka;

import com.pgmanagement.common.event.EventType;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;

import java.util.List;
import java.util.stream.Stream;

/**
 * Declares every event topic and its dead-letter topic at startup, so brokers do not rely on auto-creation.
 * Each event topic is paired with a ".DLT" topic.
 */
@Configuration
@ConditionalOnProperty(name = "pg.kafka.declare-topics", havingValue = "true", matchIfMissing = true)
public class KafkaTopicsConfig {

    @Bean
    NewTopics pgEventTopics(@Value("${pg.kafka.partitions:3}") int partitions,
                            @Value("${pg.kafka.replicas:1}") short replicas) {
        List<NewTopic> topics = EventType.Topics.ALL.stream()
                .flatMap(topic -> Stream.of(topic, EventType.Topics.deadLetterOf(topic)))
                .map(name -> new NewTopic(name, partitions, replicas))
                .toList();
        return new NewTopics(topics.toArray(NewTopic[]::new));
    }
}
