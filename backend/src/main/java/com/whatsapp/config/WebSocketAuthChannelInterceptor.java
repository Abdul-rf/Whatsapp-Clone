package com.whatsapp.config;

import com.whatsapp.entity.User;
import com.whatsapp.exception.AuthenticationException;
import com.whatsapp.service.ChatService;
import com.whatsapp.service.UserService;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Authenticates STOMP WebSocket connections using the existing JWT decoder
 * and verifies chat membership when subscribing to chat topics.
 */
@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Pattern CHAT_TOPIC_PATTERN = Pattern.compile("^/topic/chats/(\\d+)(?:/.*)?$");

    private final JwtDecoder jwtDecoder;

    private final UserService userService;

    private final ChatService chatService;

    public WebSocketAuthChannelInterceptor(
            JwtDecoder jwtDecoder,
            UserService userService,
            ChatService chatService) {

        this.jwtDecoder = jwtDecoder;
        this.userService = userService;
        this.chatService = chatService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            authenticateConnect(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            Principal user = requireAuthenticatedUser(accessor);
            authorizeSubscription(accessor.getDestination(), user.getName());
        } else if (StompCommand.SEND.equals(accessor.getCommand())) {
            requireAuthenticatedUser(accessor);
        }

        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            throw new AuthenticationException("Missing or invalid WebSocket Authorization header");
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        try {
            Jwt jwt = jwtDecoder.decode(token);
            String email = jwt.getSubject();
            if (email == null || email.isBlank()) {
                throw new AuthenticationException("JWT token has no subject");
            }
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(email, null, List.of());
            accessor.setUser(authentication);
        } catch (JwtException ex) {
            throw new AuthenticationException("Invalid or expired WebSocket JWT token");
        }
    }

    private Principal requireAuthenticatedUser(StompHeaderAccessor accessor) {
        Principal user = accessor.getUser();
        if (user == null || user.getName() == null) {
            throw new AuthenticationException("WebSocket session is not authenticated");
        }
        return user;
    }

    private void authorizeSubscription(String destination, String userEmail) {
        if (destination == null) {
            return;
        }
        Matcher matcher = CHAT_TOPIC_PATTERN.matcher(destination);
        if (matcher.matches()) {
            Long chatId = Long.parseLong(matcher.group(1));
            User user = userService.findUserByEmail(userEmail);
            chatService.findChatForParticipant(chatId, user.getId());
        }
    }
}
