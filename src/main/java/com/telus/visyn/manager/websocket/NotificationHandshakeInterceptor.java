package com.telus.visyn.manager.websocket;

import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * 通知 WebSocket 只校验用户登录态，不依赖具体业务资源。
 */
@Component
@Slf4j
public class NotificationHandshakeInterceptor implements HandshakeInterceptor {

    private final UserService userService;

    public NotificationHandshakeInterceptor(UserService userService) {
        this.userService = userService;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes) {
        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
            return false;
        }
        try {
            User loginUser = userService.getLoginUser(servletRequest.getServletRequest());
            if (loginUser == null || loginUser.getId() == null) {
                return false;
            }
            attributes.put("userId", loginUser.getId());
            return true;
        } catch (BusinessException e) {
            log.debug("通知 WebSocket 握手因未登录被拒绝");
            return false;
        }
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            @Nullable Exception exception) {
        // 无需后置处理
    }
}
