package com.telus.visyn.manager.rabbitmq;

import com.telus.visyn.manager.rabbitmq.model.NotificationPushEvent;
import com.telus.visyn.manager.websocket.NotificationWebSocketHandler;
import com.telus.visyn.model.vo.notification.UserNotificationVO;
import com.telus.visyn.service.UserNotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class NotificationPushConsumer {

    private final UserNotificationService userNotificationService;
    private final NotificationWebSocketHandler notificationWebSocketHandler;

    public NotificationPushConsumer(
            UserNotificationService userNotificationService,
            NotificationWebSocketHandler notificationWebSocketHandler) {
        this.userNotificationService = userNotificationService;
        this.notificationWebSocketHandler = notificationWebSocketHandler;
    }

    @RabbitListener(queues = "#{notificationPushQueue.name}")
    public void consume(NotificationPushEvent event) {
        if (event == null
                || event.schemaVersion() != 1
                || event.notificationId() == null
                || event.recipientId() == null) {
            log.warn("忽略格式不合法的通知推送事件：{}", event);
            return;
        }
        if (!notificationWebSocketHandler.hasActiveSession(event.recipientId())) {
            return;
        }

        UserNotificationVO notification = userNotificationService.getNotificationVO(
                event.notificationId(), event.recipientId());
        if (notification == null) {
            log.warn("通知推送事件对应的数据不存在，notificationId={}", event.notificationId());
            return;
        }
        notificationWebSocketHandler.pushNotification(event.recipientId(), notification);
    }
}
