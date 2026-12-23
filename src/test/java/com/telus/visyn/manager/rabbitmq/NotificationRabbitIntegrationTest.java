package com.telus.visyn.manager.rabbitmq;

import com.telus.visyn.config.NotificationRabbitConfig;
import com.telus.visyn.manager.rabbitmq.model.NotificationPushEvent;
import com.telus.visyn.manager.websocket.NotificationWebSocketHandler;
import com.telus.visyn.model.vo.notification.UserNotificationVO;
import com.telus.visyn.service.UserNotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.Date;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(NotificationRabbitIntegrationTest.TestApplication.class)
@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class NotificationRabbitIntegrationTest {

    @Container
    static final RabbitMQContainer RABBITMQ = new RabbitMQContainer(
            DockerImageName.parse("rabbitmq:4.1-management-alpine"));

    @DynamicPropertySource
    static void rabbitProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registry.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBITMQ::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBITMQ::getAdminPassword);
        registry.add("spring.rabbitmq.publisher-confirm-type", () -> "correlated");
        registry.add("spring.rabbitmq.publisher-returns", () -> true);
    }

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private NotificationWebSocketHandler webSocketHandler;

    @Autowired
    private UserNotificationService notificationService;

    @Test
    void shouldDeliverRabbitEventToLocalWebSocketSession() throws Exception {
        long notificationId = 100L;
        long recipientId = 200L;
        CountDownLatch delivered = new CountDownLatch(1);
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("integration-session");
        when(session.getAttributes()).thenReturn(Map.of("userId", recipientId));
        when(session.isOpen()).thenReturn(true);
        doAnswer(invocation -> {
            delivered.countDown();
            return null;
        }).when(session).sendMessage(any(TextMessage.class));
        webSocketHandler.afterConnectionEstablished(session);

        UserNotificationVO notification = new UserNotificationVO();
        notification.setId(notificationId);
        notification.setType("PICTURE_REVIEW_PASSED");
        when(notificationService.getNotificationVO(notificationId, recipientId))
                .thenReturn(notification);

        rabbitTemplate.convertAndSend(
                NotificationRabbitConfig.NOTIFICATION_EXCHANGE,
                "",
                new NotificationPushEvent(
                        1,
                        notificationId,
                        recipientId,
                        "PICTURE_REVIEW_PASSED",
                        new Date())
        );

        assertTrue(delivered.await(10, TimeUnit.SECONDS));
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = {
            DataSourceAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class,
            RedisAutoConfiguration.class,
            RedisRepositoriesAutoConfiguration.class
    })
    @Import({
            NotificationRabbitConfig.class,
            NotificationPushConsumer.class,
            NotificationWebSocketHandler.class
    })
    static class TestApplication {

        @Bean
        UserNotificationService userNotificationService() {
            return mock(UserNotificationService.class);
        }
    }
}
