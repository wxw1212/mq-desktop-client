package com.mqclient.config;

import com.mqclient.stream.LiveConsumeHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {
    private final LiveConsumeHandler liveConsumeHandler;

    public WebSocketConfig(LiveConsumeHandler liveConsumeHandler) {
        this.liveConsumeHandler = liveConsumeHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(liveConsumeHandler, "/ws/consume")
                .setAllowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*", "file://*", "app://*");
    }
}
