package com.telus.visyn.manager.rabbitmq;

import com.telus.visyn.config.NotificationRabbitConfig;
import com.telus.visyn.event.NotificationCreatedEvent;
import com.telus.visyn.manager.rabbitmq.model.NotificationPushEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Slf4j
public class NotificationRabbitPublisher {

    private final RabbitTemplate rabbitTemplate;

    public NotificationRabbitPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publishAfterCommit(NotificationCreatedEvent event) {
        NotificationPushEvent pushEvent = new NotificationPushEvent(
                1,
                event.notificationId(),
                event.recipientId(),
                event.notificationType(),
                event.createdTime()
        );
        try {
            rabbitTemplate.convertAndSend(
                    NotificationRabbitConfig.NOTIFICATION_EXCHANGE,
                    "",
                    pushEvent,
                    new CorrelationData(String.valueOf(event.notificationId()))
            );
        } catch (AmqpException e) {
            // 通知已可靠落库，RabbitMQ 故障只影响本次实时提醒。
            log.error("发布通知实时推送事件失败，notificationId={}", event.notificationId(), e);
        }
    }
}
