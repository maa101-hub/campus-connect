package com.campus.userservice.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.userservice.entity.Notification;
import com.campus.userservice.entity.NotificationType;
import com.campus.userservice.event.NotificationEvent;
import com.campus.userservice.event.RealtimeEventPublisher;
import com.campus.userservice.exception.BadRequestException;
import com.campus.userservice.repository.NotificationRepository;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final RealtimeEventPublisher realtimeEventPublisher;

    public NotificationService(
            NotificationRepository notificationRepository,
            RealtimeEventPublisher realtimeEventPublisher) {
        this.notificationRepository = notificationRepository;
        this.realtimeEventPublisher = realtimeEventPublisher;
    }

    public Notification createNotification(Long recipientId, Long actorId, String actorName,
                                           NotificationType type, String message, Long referenceId) {
        Notification notification = new Notification();
        notification.setRecipientId(recipientId);
        notification.setActorId(actorId);
        notification.setActorName(actorName);
        notification.setType(type);
        notification.setMessage(message);
        notification.setReferenceId(referenceId);
        notification.setRead(false);

        Notification saved = notificationRepository.save(notification);
        realtimeEventPublisher.publishNotification(
                new NotificationEvent(saved.getRecipientId(), saved));
        return saved;
    }

    public List<Notification> getNotifications(Long userId) {
        return notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId);
    }

    public long getUnreadCount(Long userId) {
        return notificationRepository.countByRecipientIdAndIsReadFalse(userId);
    }

    @Transactional
    public void markAllAsRead(Long userId) {
        notificationRepository.markAllAsRead(userId);
    }

    public void markAsRead(Long notificationId, Long recipientId) {
        Notification notification = notificationRepository.findById(notificationId)
                .filter(n -> recipientId.equals(n.getRecipientId()))
                .orElseThrow(() -> new BadRequestException("Notification not found"));
        notification.setRead(true);
        notificationRepository.save(notification);
    }
}
