package com.campus.userservice.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.campus.userservice.dto.TypingEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class RealtimeEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RealtimeEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String messagesTopic;
    private final String notificationsTopic;
    private final String readReceiptsTopic;
    private final String typingTopic;

    public RealtimeEventPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.kafka.topic.messages}") String messagesTopic,
            @Value("${app.kafka.topic.notifications}") String notificationsTopic,
            @Value("${app.kafka.topic.read-receipts}") String readReceiptsTopic,
            @Value("${app.kafka.topic.typing}") String typingTopic) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.messagesTopic = messagesTopic;
        this.notificationsTopic = notificationsTopic;
        this.readReceiptsTopic = readReceiptsTopic;
        this.typingTopic = typingTopic;
    }

    public void publishMessage(MessageEvent event) {
        publish(messagesTopic, event.getRecipientId(), event);
    }

    public void publishNotification(NotificationEvent event) {
        publish(notificationsTopic, event.getRecipientId(), event);
    }

    public void publishReadReceipt(ReadReceiptEvent event) {
        publish(readReceiptsTopic, event.getRecipientId(), event);
    }

    public void publishTyping(TypingEvent event) {
        publish(typingTopic, event.getRecipientId(), event);
    }

    private void publish(String topic, Long recipientId, Object event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(topic, String.valueOf(recipientId), payload)
                    .whenComplete((result, error) -> {
                        if (error != null) {
                            log.error("Kafka publish failed topic={} recipientId={}", topic, recipientId, error);
                        }
                    });
        } catch (JsonProcessingException ex) {
            log.error("Could not serialize Kafka event topic={}", topic, ex);
        }
    }
}
