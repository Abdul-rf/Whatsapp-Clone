package com.whatsapp.service;

import com.whatsapp.dto.MessageResponse;
import com.whatsapp.dto.PagedResponse;
import com.whatsapp.dto.ReadReceiptEvent;
import com.whatsapp.dto.SendMessageRequest;
import com.whatsapp.entity.Chat;
import com.whatsapp.entity.ChatParticipant;
import com.whatsapp.entity.Message;
import com.whatsapp.entity.MessageStatus;
import com.whatsapp.entity.MessageType;
import com.whatsapp.entity.User;
import com.whatsapp.exception.BadRequestException;
import com.whatsapp.exception.ResourceNotFoundException;
import com.whatsapp.repository.ChatParticipantRepository;
import com.whatsapp.repository.ChatRepository;
import com.whatsapp.repository.MessageRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class MessageService {

    private static final int MAX_PAGE_SIZE = 100;

    private final MessageRepository messageRepository;

    private final ChatRepository chatRepository;

    private final ChatParticipantRepository chatParticipantRepository;

    private final ChatService chatService;

    private final UserService userService;

    private final SimpMessagingTemplate messagingTemplate;

    public MessageService(
            MessageRepository messageRepository,
            ChatRepository chatRepository,
            ChatParticipantRepository chatParticipantRepository,
            ChatService chatService,
            UserService userService,
            SimpMessagingTemplate messagingTemplate) {

        this.messageRepository = messageRepository;
        this.chatRepository = chatRepository;
        this.chatParticipantRepository = chatParticipantRepository;
        this.chatService = chatService;
        this.userService = userService;
        this.messagingTemplate = messagingTemplate;
    }

    public MessageResponse sendMessage(Long chatId, String senderEmail, SendMessageRequest request) {
        User sender = userService.findUserByEmail(senderEmail);
        Chat chat = chatService.findChatForParticipant(chatId, sender.getId());

        MessageType type = request.getMessageType() != null
                ? request.getMessageType()
                : MessageType.TEXT;

        validateMessagePayload(type, request.getContent(), request.getMediaUrl());

        Message message = new Message();
        message.setChat(chat);
        message.setSender(sender);
        message.setMessageType(type);
        message.setContent(request.getContent() != null ? request.getContent().trim() : null);
        message.setMediaUrl(request.getMediaUrl());
        message.setStatus(MessageStatus.SENT);

        if (request.getReplyToMessageId() != null) {
            Message replyTo = messageRepository.findById(request.getReplyToMessageId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Reply target message not found with id: " + request.getReplyToMessageId()));

            if (!replyTo.getChat().getId().equals(chatId)) {
                throw new BadRequestException("Cannot reply to a message from a different chat");
            }
            message.setReplyToMessage(replyTo);
        }

        Message saved = messageRepository.save(message);

        chat.setUpdatedAt(saved.getCreatedAt());
        chatRepository.save(chat);

        MessageResponse response = MessageResponse.from(saved);
        messagingTemplate.convertAndSend("/topic/chats/" + chatId, response);
        return response;
    }

    @Transactional(readOnly = true)
    public PagedResponse<MessageResponse> getChatMessages(
            Long chatId,
            String currentUserEmail,
            int page,
            int size) {

        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Page must be >= 0 and size must be between 1 and " + MAX_PAGE_SIZE);
        }

        User currentUser = userService.findUserByEmail(currentUserEmail);
        chatService.findChatForParticipant(chatId, currentUser.getId());

        Page<MessageResponse> messagesPage = messageRepository
                .findByChatIdOrderByCreatedAtDescIdDesc(chatId, PageRequest.of(page, size))
                .map(MessageResponse::from);

        return PagedResponse.from(messagesPage);
    }

    public int markChatAsDelivered(Long chatId, String currentUserEmail) {
        User currentUser = userService.findUserByEmail(currentUserEmail);
        chatService.findChatForParticipant(chatId, currentUser.getId());
        return messageRepository.markSentMessagesAsDelivered(chatId, currentUser.getId());
    }

    public int markChatAsRead(Long chatId, String currentUserEmail) {
        User currentUser = userService.findUserByEmail(currentUserEmail);
        ChatParticipant participant = chatService.findParticipantInChat(chatId, currentUser.getId());

        LocalDateTime now = LocalDateTime.now();
        participant.setLastReadAt(now);
        chatParticipantRepository.save(participant);

        int updatedCount = messageRepository.updateStatusForOtherSenders(
                chatId,
                currentUser.getId(),
                MessageStatus.READ
        );

        ReadReceiptEvent receipt = new ReadReceiptEvent();
        receipt.setChatId(chatId);
        receipt.setReaderId(currentUser.getId());
        receipt.setReaderName(currentUser.getName());
        receipt.setUpdatedCount(updatedCount);
        receipt.setReadAt(now);
        messagingTemplate.convertAndSend("/topic/chats/" + chatId + "/receipts", receipt);

        return updatedCount;
    }

    public MessageResponse deleteMessage(Long messageId, String currentUserEmail) {
        User currentUser = userService.findUserByEmail(currentUserEmail);
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("Message not found with id: " + messageId));

        Long chatId = message.getChat().getId();
        chatService.findChatForParticipant(chatId, currentUser.getId());

        if (!message.getSender().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("You can only delete your own messages");
        }

        message.setDeleted(true);
        message.setContent(null);
        message.setMediaUrl(null);

        Message saved = messageRepository.save(message);
        MessageResponse response = MessageResponse.from(saved);
        messagingTemplate.convertAndSend("/topic/chats/" + chatId, response);
        return response;
    }

    private void validateMessagePayload(MessageType type, String content, String mediaUrl) {
        boolean hasContent = content != null && !content.isBlank();
        boolean hasMedia = mediaUrl != null && !mediaUrl.isBlank();

        if (type == MessageType.TEXT && !hasContent) {
            throw new BadRequestException("Message content cannot be empty for TEXT messages");
        }
        if (type != MessageType.TEXT && !hasMedia) {
            throw new BadRequestException("Media URL is required for " + type + " messages");
        }
    }
}
