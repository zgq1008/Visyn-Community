package com.telus.visyn.event;

import java.util.Date;

/**
 * 通知落库后在当前应用内发布的事件。
 */
public record NotificationCreatedEvent(
        Long notificationId,
        Long recipientId,
        String notificationType,
        Date createdTime
) {
}
