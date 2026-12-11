package com.campus.userservice.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import com.campus.userservice.dto.TypingEvent;

@Component
public class RealtimeEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RealtimeEventPublisher.class);

    private final SimpMessagingTemplate messagingTemplate;

    public RealtimeEventPublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void publishMessage(MessageEvent event) {
        send("/topic/messages/" + event.getRecipientId(), event.getMessage());
    }

    public void publishNotification(NotificationEvent event) {
        send("/topic/notifications/" + event.getRecipientId(), event.getNotification());
    }

    public void publishReadReceipt(ReadReceiptEvent event) {
        java.util.Map<String, Object> receipt = java.util.Map.of(
                "type", "READ_RECEIPT",
                "readBy", event.getReadBy(),
                "conversationWith", event.getConversationWith());
        send("/topic/messages/" + event.getRecipientId(), receipt);
    }

    public void publishTyping(TypingEvent event) {
        send("/topic/typing/" + event.getRecipientId(), event);
    }

    private void send(String destination, Object payload) {
        try {
            messagingTemplate.convertAndSend(destination, payload);
        } catch (MessagingException ex) {
            log.error("Could not deliver realtime event destination={}", destination, ex);
        }
    }
}
