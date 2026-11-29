package com.whatsapp.controller;

import com.whatsapp.dto.MessageResponse;
import com.whatsapp.dto.PagedResponse;
import com.whatsapp.dto.SendMessageRequest;
import com.whatsapp.service.MessageService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
public class MessageController {

    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    // POST /chats/{chatId}/messages
    @PostMapping("/chats/{chatId}/messages")
    public MessageResponse sendMessage(
            @PathVariable Long chatId,
            @Valid @RequestBody SendMessageRequest request,
            Authentication authentication) {

        return messageService.sendMessage(chatId, authentication.getName(), request);
    }

    // GET /chats/{chatId}/messages?page=0&size=30
    @GetMapping("/chats/{chatId}/messages")
    public PagedResponse<MessageResponse> getChatMessages(
            @PathVariable Long chatId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size,
            Authentication authentication) {

        return messageService.getChatMessages(chatId, authentication.getName(), page, size);
    }

    // PATCH /chats/{chatId}/messages/delivered
    @PatchMapping("/chats/{chatId}/messages/delivered")
    public Map<String, Integer> markChatAsDelivered(
            @PathVariable Long chatId,
            Authentication authentication) {

        int updatedCount = messageService.markChatAsDelivered(chatId, authentication.getName());
        return Map.of("updatedCount", updatedCount);
    }

    // PATCH /chats/{chatId}/messages/read
    @PatchMapping("/chats/{chatId}/messages/read")
    public Map<String, Integer> markChatAsRead(
            @PathVariable Long chatId,
            Authentication authentication) {

        int updatedCount = messageService.markChatAsRead(chatId, authentication.getName());
        return Map.of("updatedCount", updatedCount);
    }

    // DELETE /messages/{messageId}
    @DeleteMapping("/messages/{messageId}")
    public MessageResponse deleteMessage(
            @PathVariable Long messageId,
            Authentication authentication) {

        return messageService.deleteMessage(messageId, authentication.getName());
    }
}
