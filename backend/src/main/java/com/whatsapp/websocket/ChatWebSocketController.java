package com.whatsapp.websocket;

import com.whatsapp.dto.SendMessageRequest;
import com.whatsapp.dto.TypingEvent;
import com.whatsapp.dto.WsChatMessageRequest;
import com.whatsapp.entity.User;
import com.whatsapp.exception.BadRequestException;
import com.whatsapp.service.ChatService;
import com.whatsapp.service.MessageService;
import com.whatsapp.service.UserService;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.Map;

/**
 * Handles real-time STOMP WebSocket commands for chat messages, typing indicators, and read receipts.
 */
@Controller
public class ChatWebSocketController {

    private final MessageService messageService;

    private final ChatService chatService;

    private final UserService userService;

    private final SimpMessagingTemplate messagingTemplate;

    public ChatWebSocketController(
            MessageService messageService,
            ChatService chatService,
            UserService userService,
            SimpMessagingTemplate messagingTemplate) {

        this.messageService = messageService;
        this.chatService = chatService;
        this.userService = userService;
        this.messagingTemplate = messagingTemplate;
    }

    @MessageMapping("/chat.send")
    public void sendMessage(
            @Payload WsChatMessageRequest payload,
            Principal principal) {

        if (payload.getChatId() == null) {
            throw new BadRequestException("chatId is required");
        }

        SendMessageRequest request = new SendMessageRequest();
        request.setContent(payload.getContent());
        request.setMessageType(payload.getMessageType());
        request.setMediaUrl(payload.getMediaUrl());
        request.setReplyToMessageId(payload.getReplyToMessageId());

        messageService.sendMessage(payload.getChatId(), principal.getName(), request);
    }

    @MessageMapping("/chat.typing")
    public void sendTypingIndicator(
            @Payload TypingEvent payload,
            Principal principal) {

        if (payload.getChatId() == null) {
            throw new BadRequestException("chatId is required");
        }

        User user = userService.findUserByEmail(principal.getName());
        chatService.findChatForParticipant(payload.getChatId(), user.getId());

        TypingEvent event = new TypingEvent();
        event.setChatId(payload.getChatId());
        event.setUserId(user.getId());
        event.setUserName(user.getName());
        event.setTyping(payload.isTyping());

        messagingTemplate.convertAndSend("/topic/chats/" + payload.getChatId() + "/typing", event);
    }

    @MessageMapping("/chat.read")
    public void markAsRead(
            @Payload Map<String, Long> payload,
            Principal principal) {

        Long chatId = payload != null ? payload.get("chatId") : null;
        if (chatId == null) {
            throw new BadRequestException("chatId is required");
        }

        messageService.markChatAsRead(chatId, principal.getName());
    }
}
