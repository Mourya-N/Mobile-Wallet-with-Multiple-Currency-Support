package com.novapay.common.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class OutboxService {

    private static final Logger log = LoggerFactory.getLogger(OutboxService.class);

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;
    private final boolean kafkaEnabled;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxService(
            OutboxEventRepository repository,
            ObjectMapper objectMapper,
            @Value("${novapay.kafka.enabled:false}") boolean kafkaEnabled,
            @Autowired(required = false) KafkaTemplate<String, String> kafkaTemplate) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.kafkaEnabled = kafkaEnabled;
        this.kafkaTemplate = kafkaTemplate;
    }

    public void enqueue(String aggregateType, String aggregateId, String eventType, String topic, Object payload) {
        try {
            OutboxEvent event = new OutboxEvent();
            event.setAggregateType(aggregateType);
            event.setAggregateId(aggregateId);
            event.setEventType(eventType);
            event.setTopic(topic);
            event.setPayload(objectMapper.writeValueAsString(payload));
            repository.save(event);
        } catch (Exception e) {
            log.warn("Failed to enqueue outbox event {}: {}", eventType, e.getMessage());
        }
    }

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void publishPending() {
        if (!kafkaEnabled || kafkaTemplate == null) {
            return;
        }
        List<OutboxEvent> pending = repository.findTop50ByPublishedFalseOrderByCreatedAtAsc();
        for (OutboxEvent event : pending) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayload()).get();
                event.setPublished(true);
                event.setPublishedAt(Instant.now());
                repository.save(event);
            } catch (Exception ex) {
                event.setRetryCount(event.getRetryCount() + 1);
                repository.save(event);
                log.warn("Kafka publish failed for event {}: {}", event.getId(), ex.getMessage());
            }
        }
    }
}
