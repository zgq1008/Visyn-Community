package com.telus.visyn.manager.rabbitmq;

import com.telus.visyn.manager.rabbitmq.model.NotificationPushEvent;
import com.telus.visyn.manager.websocket.NotificationWebSocketHandler;
import com.telus.visyn.model.vo.notification.UserNotificationVO;
import com.telus.visyn.service.UserNotificationService;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NotificationPushConsumerTest {

    private final UserNotificationService notificationService = mock(UserNotificationService.class);
    private final NotificationWebSocketHandler webSocketHandler = mock(NotificationWebSocketHandler.class);
    private final NotificationPushConsumer consumer =
            new NotificationPushConsumer(notificationService, webSocketHandler);

    @Test
    void shouldSkipDatabaseLookupWhenRecipientIsOffline() {
        NotificationPushEvent event = new NotificationPushEvent(
                1, 10L, 20L, "PICTURE_REVIEW_PASSED", new Date());
        when(webSocketHandler.hasActiveSession(20L)).thenReturn(false);

        consumer.consume(event);

        verifyNoInteractions(notificationService);
        verify(webSocketHandler, never()).pushNotification(anyLong(), any());
    }

    @Test
    void shouldPushStoredNotificationToOnlineRecipient() {
        NotificationPushEvent event = new NotificationPushEvent(
                1, 10L, 20L, "PICTURE_REVIEW_PASSED", new Date());
        UserNotificationVO notification = new UserNotificationVO();
        notification.setId(10L);
        when(webSocketHandler.hasActiveSession(20L)).thenReturn(true);
        when(notificationService.getNotificationVO(10L, 20L)).thenReturn(notification);

        consumer.consume(event);

        verify(webSocketHandler).pushNotification(20L, notification);
    }
}
