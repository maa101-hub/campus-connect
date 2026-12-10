package com.campus.userservice.event;

import com.campus.userservice.entity.Notification;

public class NotificationEvent {

    private Long recipientId;
    private Notification notification;

    public NotificationEvent() {}

    public NotificationEvent(Long recipientId, Notification notification) {
        this.recipientId = recipientId;
        this.notification = notification;
    }

    public Long getRecipientId() { return recipientId; }
    public void setRecipientId(Long recipientId) { this.recipientId = recipientId; }

    public Notification getNotification() { return notification; }
    public void setNotification(Notification notification) { this.notification = notification; }
}
