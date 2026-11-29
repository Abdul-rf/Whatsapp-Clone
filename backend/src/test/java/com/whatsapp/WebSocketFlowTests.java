package com.whatsapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.whatsapp.dto.AuthRequest;
import com.whatsapp.dto.AuthResponse;
import com.whatsapp.dto.ChatResponse;
import com.whatsapp.dto.MessageResponse;
import com.whatsapp.dto.PresenceEvent;
import com.whatsapp.dto.PrivateChatRequest;
import com.whatsapp.dto.ReadReceiptEvent;
import com.whatsapp.dto.TypingEvent;
import com.whatsapp.dto.UserRequest;
import com.whatsapp.dto.UserResponse;
import com.whatsapp.dto.WsChatMessageRequest;
import com.whatsapp.entity.Message;
import com.whatsapp.repository.ChatRepository;
import com.whatsapp.repository.MessageRepository;
import com.whatsapp.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebSocketFlowTests {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private ChatRepository chatRepository;

    @Autowired
    private UserRepository userRepository;

    private final List<Long> createdChatIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long chatId : createdChatIds) {
            List<Message> messages = messageRepository
                    .findByChatIdOrderByCreatedAtDescIdDesc(chatId, Pageable.unpaged())
                    .getContent();
            messageRepository.deleteAll(messages);
            chatRepository.findById(chatId).ifPresent(chatRepository::delete);
        }
        createdChatIds.clear();

        for (Long userId : createdUserIds) {
            userRepository.findById(userId).ifPresent(userRepository::delete);
        }
        createdUserIds.clear();
    }

    private record UserSession(long id, String token) {}

    private UserSession registerAndLogin(String name, String email, String phone) {
        UserRequest req = new UserRequest();
        req.setName(name);
        req.setEmail(email);
        req.setPhone(phone);
        req.setPassword("password123");

        ResponseEntity<UserResponse> regResp = restTemplate.postForEntity("/users", req, UserResponse.class);
        assertTrue(regResp.getStatusCode().is2xxSuccessful());
        long userId = regResp.getBody().getId();
        createdUserIds.add(userId);

        AuthRequest login = new AuthRequest();
        login.setEmail(email);
        login.setPassword("password123");
        ResponseEntity<AuthResponse> authResp = restTemplate.postForEntity("/auth/login", login, AuthResponse.class);
        assertTrue(authResp.getStatusCode().is2xxSuccessful());

        return new UserSession(userId, authResp.getBody().getToken());
    }

    private WebSocketStompClient createStompClient() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(mapper);

        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(converter);
        return stompClient;
    }

    private StompSession connectWithJwt(WebSocketStompClient client, String token) throws Exception {
        StompHeaders connectHeaders = new StompHeaders();
        if (token != null) {
            connectHeaders.add("Authorization", "Bearer " + token);
        }
        String url = "ws://localhost:" + port + "/ws";
        return client.connectAsync(
                        url,
                        new WebSocketHttpHeaders(),
                        connectHeaders,
                        new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS);
    }

    private UserResponse fetchCurrentUser(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(
                "/users/me",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                UserResponse.class
        ).getBody();
    }

    @Test
    void unauthenticatedWebSocketConnectIsRejected() {
        WebSocketStompClient client = createStompClient();
        assertThrows(Exception.class, () -> connectWithJwt(client, null));
    }

    @Test
    void realTimeMessagingTypingReceiptsAndPresenceWorkEndToEnd() throws Exception {
        UserSession alice = registerAndLogin("Alice WS", "alice.ws@example.com", "6111111111");
        UserSession bob = registerAndLogin("Bob WS", "bob.ws@example.com", "6222222222");

        // Create a private chat between Alice and Bob
        HttpHeaders aliceHeaders = new HttpHeaders();
        aliceHeaders.setBearerAuth(alice.token());
        PrivateChatRequest chatReq = new PrivateChatRequest();
        chatReq.setTargetUserId(bob.id());

        ResponseEntity<ChatResponse> chatResp = restTemplate.postForEntity(
                "/chats/private",
                new HttpEntity<>(chatReq, aliceHeaders),
                ChatResponse.class
        );
        assertTrue(chatResp.getStatusCode().is2xxSuccessful());
        long chatId = chatResp.getBody().getId();
        createdChatIds.add(chatId);

        WebSocketStompClient aliceClient = createStompClient();
        WebSocketStompClient bobClient = createStompClient();

        CompletableFuture<PresenceEvent> presenceOnlineFuture = new CompletableFuture<>();
        StompSession aliceSession = connectWithJwt(aliceClient, alice.token());

        aliceSession.subscribe("/topic/presence", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return PresenceEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                PresenceEvent event = (PresenceEvent) payload;
                if (event.getUserId().equals(bob.id()) && event.isOnline()) {
                    presenceOnlineFuture.complete(event);
                }
            }
        });

        StompSession bobSession = connectWithJwt(bobClient, bob.token());

        // Verify Bob's presence broadcast and DB online flag
        PresenceEvent bobOnlineEvent = presenceOnlineFuture.get(5, TimeUnit.SECONDS);
        assertTrue(bobOnlineEvent.isOnline());
        assertTrue(fetchCurrentUser(bob.token()).isOnline());

        // Bob subscribes to chat messages, typing indicators, and read receipts
        CompletableFuture<MessageResponse> receivedMessage = new CompletableFuture<>();
        CompletableFuture<TypingEvent> receivedTyping = new CompletableFuture<>();
        CompletableFuture<ReadReceiptEvent> receivedReceipt = new CompletableFuture<>();

        bobSession.subscribe("/topic/chats/" + chatId, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return MessageResponse.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                receivedMessage.complete((MessageResponse) payload);
            }
        });

        bobSession.subscribe("/topic/chats/" + chatId + "/typing", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return TypingEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                receivedTyping.complete((TypingEvent) payload);
            }
        });

        bobSession.subscribe("/topic/chats/" + chatId + "/receipts", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return ReadReceiptEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                receivedReceipt.complete((ReadReceiptEvent) payload);
            }
        });

        // Give SimpleBroker a brief moment to register subscriptions before sending frames
        Thread.sleep(200);

        // 1. Alice sends typing event
        TypingEvent typingReq = new TypingEvent();
        typingReq.setChatId(chatId);
        typingReq.setTyping(true);
        aliceSession.send("/app/chat.typing", typingReq);

        TypingEvent typingBroadcast = receivedTyping.get(5, TimeUnit.SECONDS);
        assertTrue(typingBroadcast.isTyping());
        assertEquals(alice.id(), typingBroadcast.getUserId());

        // 2. Alice sends a real-time chat message
        WsChatMessageRequest wsMsg = new WsChatMessageRequest();
        wsMsg.setChatId(chatId);
        wsMsg.setContent("Hello over WebSocket!");
        aliceSession.send("/app/chat.send", wsMsg);

        MessageResponse msgBroadcast = receivedMessage.get(5, TimeUnit.SECONDS);
        assertEquals("Hello over WebSocket!", msgBroadcast.getContent());
        assertEquals(alice.id(), msgBroadcast.getSenderId());

        // 3. Bob marks chat as read over WebSocket -> triggers ReadReceiptEvent
        bobSession.send("/app/chat.read", Map.of("chatId", chatId));

        ReadReceiptEvent receiptBroadcast = receivedReceipt.get(5, TimeUnit.SECONDS);
        assertEquals(chatId, receiptBroadcast.getChatId());
        assertEquals(bob.id(), receiptBroadcast.getReaderId());
        assertEquals(1, receiptBroadcast.getUpdatedCount());

        // 4. Bob disconnects -> online becomes false and lastSeen is recorded
        CompletableFuture<PresenceEvent> presenceOfflineFuture = new CompletableFuture<>();
        aliceSession.subscribe("/topic/presence", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return PresenceEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                PresenceEvent event = (PresenceEvent) payload;
                if (event.getUserId().equals(bob.id()) && !event.isOnline()) {
                    presenceOfflineFuture.complete(event);
                }
            }
        });

        bobSession.disconnect();
        PresenceEvent bobOfflineEvent = presenceOfflineFuture.get(5, TimeUnit.SECONDS);
        assertFalse(bobOfflineEvent.isOnline());
        assertNotNull(bobOfflineEvent.getLastSeen());

        UserResponse bobAfterDisconnect = fetchCurrentUser(bob.token());
        assertFalse(bobAfterDisconnect.isOnline());
        assertNotNull(bobAfterDisconnect.getLastSeen());

        aliceSession.disconnect();
    }
}
