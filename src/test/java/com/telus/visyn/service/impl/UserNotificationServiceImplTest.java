package com.telus.visyn.service.impl;

import com.telus.visyn.event.NotificationCreatedEvent;
import com.telus.visyn.mapper.UserNotificationMapper;
import com.telus.visyn.model.dto.notification.NotificationCreateCommand;
import com.telus.visyn.model.entity.UserNotification;
import com.telus.visyn.model.enums.NotificationTypeEnum;
import com.telus.visyn.model.vo.notification.NotificationDataVO;
import com.telus.visyn.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserNotificationServiceImplTest {

    private final UserNotificationMapper mapper = mock(UserNotificationMapper.class);
    private final UserService userService = mock(UserService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final UserNotificationServiceImpl service = new UserNotificationServiceImpl();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        ReflectionTestUtils.setField(service, "userService", userService);
        ReflectionTestUtils.setField(service, "applicationEventPublisher", eventPublisher);
    }

    @Test
    void shouldPersistNotificationThenPublishLocalEvent() {
        when(mapper.insert(any(UserNotification.class))).thenAnswer(invocation -> {
            UserNotification notification = invocation.getArgument(0);
            notification.setId(99L);
            return 1;
        });
        NotificationDataVO data = new NotificationDataVO();
        data.setPictureName("测试图片");
        NotificationCreateCommand command = new NotificationCreateCommand();
        command.setRecipientId(10L);
        command.setActorId(20L);
        command.setType(NotificationTypeEnum.PICTURE_REVIEW_PASSED);
        command.setTitle("图片审核通过");
        command.setContent("你的图片已通过审核");
        command.setBizType("PICTURE");
        command.setBizId(30L);
        command.setData(data);

        UserNotification saved = service.createNotification(command);

        assertEquals(99L, saved.getId());
        assertEquals("PICTURE_REVIEW_PASSED", saved.getType());
        assertEquals(0, saved.getIsRead());
        assertFalse(saved.getDataJson().isBlank());
        assertNotNull(saved.getCreateTime());
        ArgumentCaptor<NotificationCreatedEvent> eventCaptor =
                ArgumentCaptor.forClass(NotificationCreatedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(99L, eventCaptor.getValue().notificationId());
        assertEquals(10L, eventCaptor.getValue().recipientId());
    }
}
