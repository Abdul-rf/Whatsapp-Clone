package com.whatsapp.websocket;

import com.whatsapp.dto.PresenceEvent;
import com.whatsapp.service.UserService;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.security.Principal;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Updates User online/lastSeen state and broadcasts presence events
 * when authenticated WebSocket sessions connect or disconnect.
 */
@Component
public class WebSocketPresenceListener {

    private final ConcurrentHashMap<String, Set<String>> activeSessionsByEmail = new ConcurrentHashMap<>();

    private final UserService userService;

    private final SimpMessagingTemplate messagingTemplate;

    public WebSocketPresenceListener(
            UserService userService,
            @Lazy SimpMessagingTemplate messagingTemplate) {

        this.userService = userService;
        this.messagingTemplate = messagingTemplate;
    }

    @EventListener
    public void handleSessionConnected(SessionConnectedEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        Principal user = accessor.getUser();
        String sessionId = accessor.getSessionId();

        if (user == null || user.getName() == null || sessionId == null) {
            return;
        }

        String email = user.getName();
        Set<String> sessions = activeSessionsByEmail.computeIfAbsent(
                email, key -> ConcurrentHashMap.newKeySet());

        boolean becameOnline = sessions.isEmpty();
        sessions.add(sessionId);

        if (becameOnline) {
            PresenceEvent presence = userService.updateOnlineStatus(email, true);
            messagingTemplate.convertAndSend("/topic/presence", presence);
        }
    }

    @EventListener
    public void handleSessionDisconnected(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        Principal user = accessor.getUser();
        String sessionId = accessor.getSessionId();

        if (user == null || user.getName() == null || sessionId == null) {
            return;
        }

        String email = user.getName();
        Set<String> sessions = activeSessionsByEmail.get(email);
        if (sessions == null) {
            return;
        }

        sessions.remove(sessionId);
        if (sessions.isEmpty()) {
            activeSessionsByEmail.remove(email, sessions);
            PresenceEvent presence = userService.updateOnlineStatus(email, false);
            messagingTemplate.convertAndSend("/topic/presence", presence);
        }
    }
}
