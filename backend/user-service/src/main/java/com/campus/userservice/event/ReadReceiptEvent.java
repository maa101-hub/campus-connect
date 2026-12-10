package com.campus.userservice.event;

public class ReadReceiptEvent {

    private Long recipientId;
    private Long readBy;
    private Long conversationWith;

    public ReadReceiptEvent() {}

    public ReadReceiptEvent(Long recipientId, Long readBy, Long conversationWith) {
        this.recipientId = recipientId;
        this.readBy = readBy;
        this.conversationWith = conversationWith;
    }

    public Long getRecipientId() { return recipientId; }
    public void setRecipientId(Long recipientId) { this.recipientId = recipientId; }

    public Long getReadBy() { return readBy; }
    public void setReadBy(Long readBy) { this.readBy = readBy; }

    public Long getConversationWith() { return conversationWith; }
    public void setConversationWith(Long conversationWith) { this.conversationWith = conversationWith; }
}
