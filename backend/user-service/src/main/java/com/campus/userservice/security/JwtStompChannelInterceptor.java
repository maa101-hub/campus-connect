package com.campus.userservice.security;

import java.security.Principal;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;

public class JwtStompChannelInterceptor implements ChannelInterceptor {

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
        StompCommand command = accessor.getCommand();

        if (command == StompCommand.CONNECT) {
            Principal principal = principalFromSession(accessor);
            if (principal == null) {
                throw new MessagingException("Authentication is required for WebSocket connections");
            }
            accessor.setUser(principal);
        }

        if (command == StompCommand.SUBSCRIBE) {
            Principal principal = accessor.getUser();
            if (!(principal instanceof WebSocketUserPrincipal user)) {
                throw new MessagingException("Authentication is required for subscriptions");
            }
            assertUserTopic(accessor.getDestination(), user.userId());
        }

        return message;
    }

    private Principal principalFromSession(StompHeaderAccessor accessor) {
        if (accessor.getUser() != null) {
            return accessor.getUser();
        }
        if (accessor.getSessionAttributes() == null) {
            return null;
        }
        Object principal = accessor.getSessionAttributes().get("authenticatedPrincipal");
        return principal instanceof Principal ? (Principal) principal : null;
    }

    private void assertUserTopic(String destination, Long userId) {
        if (destination == null) {
            throw new MessagingException("Subscription destination is required");
        }
        String[] segments = destination.split("/");
        String lastSegment = segments[segments.length - 1];
        if ((destination.startsWith("/topic/messages/")
                || destination.startsWith("/topic/notifications/")
                || destination.startsWith("/topic/typing/"))
                && !String.valueOf(userId).equals(lastSegment)) {
            throw new MessagingException("You can only subscribe to your own real-time channel");
        }
    }
}
