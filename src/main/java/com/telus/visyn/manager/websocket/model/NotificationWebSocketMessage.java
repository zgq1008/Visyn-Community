package com.telus.visyn.manager.websocket.model;

import com.telus.visyn.model.vo.notification.UserNotificationVO;

public record NotificationWebSocketMessage(
        String event,
        UserNotificationVO notification
) {
    public static final String NOTIFICATION_CREATED = "NOTIFICATION_CREATED";

    public static NotificationWebSocketMessage created(UserNotificationVO notification) {
        return new NotificationWebSocketMessage(NOTIFICATION_CREATED, notification);
    }
}
