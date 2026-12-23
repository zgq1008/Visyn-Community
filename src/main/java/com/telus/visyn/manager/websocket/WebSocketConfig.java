package com.telus.visyn.manager.websocket;

import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * WebSocket 配置类  定义连接
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    @Resource
    private PictureEditHandler pictureEditHandler;
    @Resource
    private WsHandshakeInterceptor wsHandshakeInterceptor;
    @Resource
    private NotificationWebSocketHandler notificationWebSocketHandler;
    @Resource
    private NotificationHandshakeInterceptor notificationHandshakeInterceptor;

    @Value("${visyn.websocket.allowed-origins:http://localhost:15173,http://localhost:5173,http://localhost:3000}")
    private String[] allowedOrigins;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(pictureEditHandler, "/ws/picture/edit")
                .addInterceptors(wsHandshakeInterceptor)
                .setAllowedOrigins(allowedOrigins);

        registry.addHandler(notificationWebSocketHandler, "/ws/notification")
                .addInterceptors(notificationHandshakeInterceptor)
                .setAllowedOrigins(allowedOrigins);

    }
}
