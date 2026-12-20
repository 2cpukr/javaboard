package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationType;

/**
 * A notification was made (published in the transaction that made it). This is where delivery channels such as app
 * push attach, each honouring the member's {@link NotificationChannelService} choice.
 */
public record NotificationCreatedEvent(Long notificationId, Long userId, NotificationType type) {
}
