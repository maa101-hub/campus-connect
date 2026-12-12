package com.campus.userservice.config;

import java.security.Principal;
import java.util.Map;

import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.NonNull;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.util.StringUtils;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;
import com.campus.userservice.security.JwtHandshakeInterceptor;
import com.campus.userservice.security.JwtStompChannelInterceptor;
import com.campus.userservice.security.JwtUtil;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final JwtUtil jwtUtil;
    @NonNull
    private final String[] allowedOrigins;

    public WebSocketConfig(
            JwtUtil jwtUtil,
            @Value("${FRONTEND_URL:http://localhost:5173}") String frontendUrl) {
        this.jwtUtil = jwtUtil;
        this.allowedOrigins = StringUtils.commaDelimitedListToStringArray(frontendUrl);
    }

    @Override
    public void registerStompEndpoints(@NonNull StompEndpointRegistry registry) {
        // The endpoint the client will connect to
        registry.addEndpoint("/ws")
                .addInterceptors(new JwtHandshakeInterceptor(jwtUtil))
                .setHandshakeHandler(new DefaultHandshakeHandler() {
                    @Override
                    protected Principal determineUser(
                            @NonNull ServerHttpRequest request,
                            @NonNull WebSocketHandler wsHandler,
                            @NonNull Map<String, Object> attributes) {
                        Object principal = attributes.get("authenticatedPrincipal");
                        return principal instanceof Principal authenticated
                                ? authenticated
                                : null;
                    }
                })
                .setAllowedOriginPatterns(allowedOrigins)
                .withSockJS();
    }

    @Override
    public void configureMessageBroker(@NonNull MessageBrokerRegistry registry) {
        // Prefix for messages sent FROM client TO server (e.g. /app/chat)
        registry.setApplicationDestinationPrefixes("/app");
        // Prefix for messages sent FROM server TO client
        registry.enableSimpleBroker("/user", "/topic");
        // Prefix used to send messages to specific users
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(@NonNull ChannelRegistration registration) {
        registration.interceptors(new JwtStompChannelInterceptor());
    }
}
