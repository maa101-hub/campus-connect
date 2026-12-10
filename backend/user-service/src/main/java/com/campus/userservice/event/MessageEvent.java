package com.campus.userservice.event;

import com.campus.userservice.dto.MessageResponse;

public class MessageEvent {

    private Long recipientId;
    private MessageResponse message;

    public MessageEvent() {}

    public MessageEvent(Long recipientId, MessageResponse message) {
        this.recipientId = recipientId;
        this.message = message;
    }

    public Long getRecipientId() { return recipientId; }
    public void setRecipientId(Long recipientId) { this.recipientId = recipientId; }

    public MessageResponse getMessage() { return message; }
    public void setMessage(MessageResponse message) { this.message = message; }
}
