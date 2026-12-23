package com.telus.visyn.manager.rabbitmq.model;

import java.util.Date;

/**
 * RabbitMQ 中传递的精简通知推送事件。
 */
public record NotificationPushEvent(
        int schemaVersion,
        Long notificationId,
        Long recipientId,
        String notificationType,
        Date createdTime
) {
}
