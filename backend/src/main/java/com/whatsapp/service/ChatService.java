package com.whatsapp.service;

import com.whatsapp.dto.ChatParticipantResponse;
import com.whatsapp.dto.ChatResponse;
import com.whatsapp.dto.GroupChatRequest;
import com.whatsapp.dto.MessageResponse;
import com.whatsapp.entity.Chat;
import com.whatsapp.entity.ChatParticipant;
import com.whatsapp.entity.ChatRole;
import com.whatsapp.entity.User;
import com.whatsapp.exception.BadRequestException;
import com.whatsapp.exception.ResourceNotFoundException;
import com.whatsapp.repository.ChatParticipantRepository;
import com.whatsapp.repository.ChatRepository;
import com.whatsapp.repository.MessageRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@Transactional
public class ChatService {

    private final ChatRepository chatRepository;

    private final ChatParticipantRepository chatParticipantRepository;

    private final MessageRepository messageRepository;

    private final UserService userService;

    public ChatService(
            ChatRepository chatRepository,
            ChatParticipantRepository chatParticipantRepository,
            MessageRepository messageRepository,
            UserService userService) {

        this.chatRepository = chatRepository;
        this.chatParticipantRepository = chatParticipantRepository;
        this.messageRepository = messageRepository;
        this.userService = userService;
    }

    public ChatResponse createOrGetPrivateChat(String currentUserEmail, Long targetUserId) {
        User currentUser = userService.findUserByEmail(currentUserEmail);
        User targetUser = userService.findUserById(targetUserId);

        if (currentUser.getId().equals(targetUser.getId())) {
            throw new BadRequestException("Cannot create a private chat with yourself");
        }

        return chatRepository
                .findPrivateChatBetweenUsers(currentUser.getId(), targetUser.getId())
                .map(chat -> toChatResponse(chat, currentUser.getId()))
                .orElseGet(() -> {
                    Chat chat = new Chat();
                    chat.setGroup(false);
                    chat.setCreatedBy(currentUser);
                    chat.addParticipant(currentUser, ChatRole.MEMBER);
                    chat.addParticipant(targetUser, ChatRole.MEMBER);

                    Chat saved = chatRepository.save(chat);
                    return toChatResponse(saved, currentUser.getId());
                });
    }

    public ChatResponse createGroupChat(String currentUserEmail, GroupChatRequest request) {
        User currentUser = userService.findUserByEmail(currentUserEmail);

        Set<Long> uniqueOtherUserIds = new LinkedHashSet<>(request.getParticipantIds());
        uniqueOtherUserIds.remove(currentUser.getId());

        if (uniqueOtherUserIds.isEmpty()) {
            throw new BadRequestException("Group must include at least one other participant");
        }

        Chat chat = new Chat();
        chat.setGroup(true);
        chat.setChatName(request.getChatName().trim());
        chat.setChatImageUrl(request.getChatImageUrl());
        chat.setCreatedBy(currentUser);
        chat.addParticipant(currentUser, ChatRole.ADMIN);

        for (Long userId : uniqueOtherUserIds) {
            User member = userService.findUserById(userId);
            chat.addParticipant(member, ChatRole.MEMBER);
        }

        Chat saved = chatRepository.save(chat);
        return toChatResponse(saved, currentUser.getId());
    }

    @Transactional(readOnly = true)
    public List<ChatResponse> getUserChats(String currentUserEmail) {
        User currentUser = userService.findUserByEmail(currentUserEmail);
        return chatRepository.findAllByUserIdOrderByUpdatedAtDesc(currentUser.getId())
                .stream()
                .map(chat -> toChatResponse(chat, currentUser.getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ChatResponse getChatById(Long chatId, String currentUserEmail) {
        User currentUser = userService.findUserByEmail(currentUserEmail);
        Chat chat = findChatForParticipant(chatId, currentUser.getId());
        return toChatResponse(chat, currentUser.getId());
    }

    public ChatResponse addParticipants(
            Long chatId,
            String currentUserEmail,
            List<Long> participantIds) {

        User currentUser = userService.findUserByEmail(currentUserEmail);
        Chat chat = findChatById(chatId);
        ensureGroupChat(chat);

        ChatParticipant caller = findParticipantOrThrow(chatId, currentUser.getId());
        ensureAdmin(caller);

        Set<Long> uniqueIds = new LinkedHashSet<>(participantIds);
        for (Long userId : uniqueIds) {
            if (!chatParticipantRepository.existsByChatIdAndUserId(chatId, userId)) {
                User userToAdd = userService.findUserById(userId);
                chat.addParticipant(userToAdd, ChatRole.MEMBER);
            }
        }

        chat.setUpdatedAt(LocalDateTime.now());
        Chat updated = chatRepository.save(chat);
        return toChatResponse(updated, currentUser.getId());
    }

    public void removeParticipant(
            Long chatId,
            Long targetUserId,
            String currentUserEmail) {

        User currentUser = userService.findUserByEmail(currentUserEmail);
        Chat chat = findChatById(chatId);
        ensureGroupChat(chat);

        ChatParticipant caller = findParticipantOrThrow(chatId, currentUser.getId());
        boolean removingSelf = currentUser.getId().equals(targetUserId);

        if (!removingSelf && caller.getRole() != ChatRole.ADMIN) {
            throw new AccessDeniedException("Only group admins can remove other participants");
        }

        ChatParticipant target = chat.getParticipants().stream()
                .filter(p -> p.getUser().getId().equals(targetUserId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User " + targetUserId + " is not a participant of chat " + chatId));

        chat.getParticipants().remove(target);

        if (chat.getParticipants().isEmpty()) {
            chatRepository.delete(chat);
            return;
        }

        // Ensure the group always has at least one ADMIN if members remain
        boolean hasAdmin = chat.getParticipants().stream()
                .anyMatch(p -> p.getRole() == ChatRole.ADMIN);
        if (!hasAdmin) {
            chat.getParticipants().get(0).setRole(ChatRole.ADMIN);
        }

        chat.setUpdatedAt(LocalDateTime.now());
        chatRepository.save(chat);
    }

    /**
     * Loads a chat and verifies the given user is a participant; reusable by messaging services.
     */
    @Transactional(readOnly = true)
    public Chat findChatForParticipant(Long chatId, Long userId) {
        Chat chat = findChatById(chatId);
        findParticipantOrThrow(chatId, userId);
        return chat;
    }

    /**
     * Loads the ChatParticipant record for a user, throwing 404 if chat does not exist or 403 if not a member.
     */
    @Transactional(readOnly = true)
    public ChatParticipant findParticipantInChat(Long chatId, Long userId) {
        findChatById(chatId);
        return findParticipantOrThrow(chatId, userId);
    }

    private Chat findChatById(Long chatId) {
        return chatRepository.findById(chatId)
                .orElseThrow(() -> new ResourceNotFoundException("Chat not found with id: " + chatId));
    }

    private ChatParticipant findParticipantOrThrow(Long chatId, Long userId) {
        return chatParticipantRepository.findByChatIdAndUserId(chatId, userId)
                .orElseThrow(() -> new AccessDeniedException("You are not a participant of this chat"));
    }

    private void ensureGroupChat(Chat chat) {
        if (!chat.isGroup()) {
            throw new BadRequestException("Participants cannot be modified in a private chat");
        }
    }

    private void ensureAdmin(ChatParticipant participant) {
        if (participant.getRole() != ChatRole.ADMIN) {
            throw new AccessDeniedException("Only group admins can perform this action");
        }
    }

    private ChatResponse toChatResponse(Chat chat, Long currentUserId) {
        ChatResponse response = new ChatResponse();
        response.setId(chat.getId());
        response.setChatName(chat.getChatName());
        response.setChatImageUrl(chat.getChatImageUrl());
        response.setGroup(chat.isGroup());
        response.setCreatedById(chat.getCreatedBy().getId());
        response.setCreatedAt(chat.getCreatedAt());
        response.setUpdatedAt(chat.getUpdatedAt());

        messageRepository.findTopByChatIdOrderByCreatedAtDescIdDesc(chat.getId())
                .map(MessageResponse::from)
                .ifPresent(response::setLastMessage);

        LocalDateTime lastReadAt = chat.getParticipants().stream()
                .filter(p -> p.getUser().getId().equals(currentUserId))
                .findFirst()
                .map(ChatParticipant::getLastReadAt)
                .orElse(null);

        long unreadCount = lastReadAt == null
                ? messageRepository.countByChatIdAndDeletedFalseAndSenderIdNot(chat.getId(), currentUserId)
                : messageRepository.countByChatIdAndDeletedFalseAndSenderIdNotAndCreatedAtAfter(
                        chat.getId(), currentUserId, lastReadAt);
        response.setUnreadCount(unreadCount);

        response.setParticipants(
                chat.getParticipants().stream()
                        .map(this::toParticipantResponse)
                        .toList()
        );
        return response;
    }

    private ChatParticipantResponse toParticipantResponse(ChatParticipant participant) {
        User user = participant.getUser();
        ChatParticipantResponse dto = new ChatParticipantResponse();
        dto.setUserId(user.getId());
        dto.setName(user.getName());
        dto.setPhone(user.getPhone());
        dto.setAbout(user.getAbout());
        dto.setProfilePictureUrl(user.getProfilePictureUrl());
        dto.setOnline(user.isOnline());
        dto.setRole(participant.getRole());
        dto.setJoinedAt(participant.getJoinedAt());
        return dto;
    }
}
