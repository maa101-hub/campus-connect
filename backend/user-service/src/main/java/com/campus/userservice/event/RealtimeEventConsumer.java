package com.campus.userservice.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import com.campus.userservice.dto.TypingEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class RealtimeEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(RealtimeEventConsumer.class);

    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;

    public RealtimeEventConsumer(ObjectMapper objectMapper, SimpMessagingTemplate messagingTemplate) {
        this.objectMapper = objectMapper;
        this.messagingTemplate = messagingTemplate;
    }

    @KafkaListener(topics = "${app.kafka.topic.messages}", groupId = "${spring.kafka.consumer.group-id}")
    public void consumeMessage(String payload) {
        try {
            MessageEvent event = objectMapper.readValue(payload, MessageEvent.class);
            if (event.getRecipientId() != null && event.getMessage() != null) {
                messagingTemplate.convertAndSend(
                        "/topic/messages/" + event.getRecipientId(),
                        event.getMessage());
            }
        } catch (Exception ex) {
            log.error("Could not consume message event", ex);
        }
    }

    @KafkaListener(topics = "${app.kafka.topic.notifications}", groupId = "${spring.kafka.consumer.group-id}")
    public void consumeNotification(String payload) {
        try {
            NotificationEvent event = objectMapper.readValue(payload, NotificationEvent.class);
            if (event.getRecipientId() != null && event.getNotification() != null) {
                messagingTemplate.convertAndSend(
                        "/topic/notifications/" + event.getRecipientId(),
                        event.getNotification());
            }
        } catch (Exception ex) {
            log.error("Could not consume notification event", ex);
        }
    }

    @KafkaListener(topics = "${app.kafka.topic.read-receipts}", groupId = "${spring.kafka.consumer.group-id}")
    public void consumeReadReceipt(String payload) {
        try {
            ReadReceiptEvent event = objectMapper.readValue(payload, ReadReceiptEvent.class);
            if (event.getRecipientId() != null) {
                Object receipt = java.util.Map.of(
                        "type", "READ_RECEIPT",
                        "readBy", event.getReadBy(),
                        "conversationWith", event.getConversationWith());
                messagingTemplate.convertAndSend(
                        "/topic/messages/" + event.getRecipientId(),
                        receipt);
            }
        } catch (Exception ex) {
            log.error("Could not consume read receipt event", ex);
        }
    }

    @KafkaListener(topics = "${app.kafka.topic.typing}", groupId = "${spring.kafka.consumer.group-id}")
    public void consumeTyping(String payload) {
        try {
            TypingEvent event = objectMapper.readValue(payload, TypingEvent.class);
            if (event.getRecipientId() != null) {
                messagingTemplate.convertAndSend(
                        "/topic/typing/" + event.getRecipientId(),
                        event);
            }
        } catch (Exception ex) {
            log.error("Could not consume typing event", ex);
        }
    }
}
