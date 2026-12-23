package com.telus.visyn.manager.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.telus.visyn.manager.websocket.model.NotificationWebSocketMessage;
import com.telus.visyn.model.vo.notification.UserNotificationVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管理当前应用实例上的用户通知 WebSocket 连接。
 */
@Component
@Slf4j
public class NotificationWebSocketHandler extends TextWebSocketHandler {

    private static final int SEND_TIME_LIMIT_MILLIS = 10_000;
    private static final int SEND_BUFFER_LIMIT_BYTES = 64 * 1024;

    private final ObjectMapper objectMapper;
    private final Map<Long, Set<WebSocketSession>> userSessions = new ConcurrentHashMap<>();

    public NotificationWebSocketHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Long userId = getUserId(session);
        if (userId == null) {
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("缺少用户登录信息"));
            return;
        }
        WebSocketSession concurrentSession = new ConcurrentWebSocketSessionDecorator(
                session, SEND_TIME_LIMIT_MILLIS, SEND_BUFFER_LIMIT_BYTES);
        userSessions.computeIfAbsent(userId, ignored -> ConcurrentHashMap.newKeySet())
                .add(concurrentSession);
        log.debug("通知 WebSocket 已连接，userId={}, sessionId={}", userId, session.getId());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        removeSession(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("通知 WebSocket 连接异常，sessionId={}", session.getId(), exception);
        removeSession(session);
        closeQuietly(session);
    }

    public boolean hasActiveSession(Long userId) {
        Set<WebSocketSession> sessions = userSessions.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            return false;
        }
        sessions.removeIf(session -> !session.isOpen());
        if (sessions.isEmpty()) {
            userSessions.remove(userId, sessions);
            return false;
        }
        return true;
    }

    public void pushNotification(Long userId, UserNotificationVO notification) {
        Set<WebSocketSession> sessions = userSessions.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }

        final TextMessage message;
        try {
            message = new TextMessage(objectMapper.writeValueAsString(
                    NotificationWebSocketMessage.created(notification)));
        } catch (JsonProcessingException e) {
            log.error("通知 WebSocket 消息序列化失败，notificationId={}", notification.getId(), e);
            return;
        }

        for (WebSocketSession session : sessions) {
            if (!session.isOpen()) {
                removeSession(session);
                continue;
            }
            try {
                session.sendMessage(message);
            } catch (IOException | RuntimeException e) {
                log.warn("通知 WebSocket 推送失败，userId={}, sessionId={}",
                        userId, session.getId(), e);
                removeSession(session);
                closeQuietly(session);
            }
        }
    }

    private Long getUserId(WebSocketSession session) {
        Object userId = session.getAttributes().get("userId");
        return userId instanceof Long value ? value : null;
    }

    private void removeSession(WebSocketSession targetSession) {
        Long userId = getUserId(targetSession);
        if (userId == null) {
            return;
        }
        Set<WebSocketSession> sessions = userSessions.get(userId);
        if (sessions == null) {
            return;
        }
        sessions.removeIf(session -> session.getId().equals(targetSession.getId()));
        if (sessions.isEmpty()) {
            userSessions.remove(userId, sessions);
        }
    }

    private void closeQuietly(WebSocketSession session) {
        try {
            if (session.isOpen()) {
                session.close();
            }
        } catch (IOException ignored) {
            // 连接已不可用，无需继续处理
        }
    }
}
