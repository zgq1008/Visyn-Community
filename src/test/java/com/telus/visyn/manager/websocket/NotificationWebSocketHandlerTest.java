package com.telus.visyn.manager.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.telus.visyn.model.vo.notification.UserNotificationVO;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationWebSocketHandlerTest {

    @Test
    void shouldPushToEverySessionOfTheSameUser() throws Exception {
        NotificationWebSocketHandler handler = new NotificationWebSocketHandler(new ObjectMapper());
        WebSocketSession first = session("first", 100L);
        WebSocketSession second = session("second", 100L);
        handler.afterConnectionEstablished(first);
        handler.afterConnectionEstablished(second);

        UserNotificationVO notification = new UserNotificationVO();
        notification.setId(200L);
        notification.setType("PICTURE_REVIEW_PASSED");
        handler.pushNotification(100L, notification);

        verify(first).sendMessage(any(TextMessage.class));
        verify(second).sendMessage(any(TextMessage.class));
        assertTrue(handler.hasActiveSession(100L));
    }

    private WebSocketSession session(String id, Long userId) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.getAttributes()).thenReturn(Map.of("userId", userId));
        when(session.isOpen()).thenReturn(true);
        return session;
    }
}
