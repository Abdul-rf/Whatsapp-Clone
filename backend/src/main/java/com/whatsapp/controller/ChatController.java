package com.whatsapp.controller;

import com.whatsapp.dto.AddParticipantsRequest;
import com.whatsapp.dto.ChatResponse;
import com.whatsapp.dto.GroupChatRequest;
import com.whatsapp.dto.PrivateChatRequest;
import com.whatsapp.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/chats")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    // POST /chats/private
    @PostMapping("/private")
    public ChatResponse createOrGetPrivateChat(
            @Valid @RequestBody PrivateChatRequest request,
            Authentication authentication) {

        return chatService.createOrGetPrivateChat(
                authentication.getName(),
                request.getTargetUserId()
        );
    }

    // POST /chats/group
    @PostMapping("/group")
    public ChatResponse createGroupChat(
            @Valid @RequestBody GroupChatRequest request,
            Authentication authentication) {

        return chatService.createGroupChat(authentication.getName(), request);
    }

    // GET /chats
    @GetMapping
    public List<ChatResponse> getUserChats(Authentication authentication) {
        return chatService.getUserChats(authentication.getName());
    }

    // GET /chats/{chatId}
    @GetMapping("/{chatId}")
    public ChatResponse getChatById(
            @PathVariable Long chatId,
            Authentication authentication) {

        return chatService.getChatById(chatId, authentication.getName());
    }

    // POST /chats/{chatId}/participants
    @PostMapping("/{chatId}/participants")
    public ChatResponse addParticipants(
            @PathVariable Long chatId,
            @Valid @RequestBody AddParticipantsRequest request,
            Authentication authentication) {

        return chatService.addParticipants(
                chatId,
                authentication.getName(),
                request.getParticipantIds()
        );
    }

    // DELETE /chats/{chatId}/participants/{userId}
    @DeleteMapping("/{chatId}/participants/{userId}")
    public String removeParticipant(
            @PathVariable Long chatId,
            @PathVariable Long userId,
            Authentication authentication) {

        chatService.removeParticipant(chatId, userId, authentication.getName());
        return "Participant removed successfully";
    }
}
