package com.whatsapp.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response representation of a 1-to-1 or group chat.
 */
public class ChatResponse {

    private Long id;

    private String chatName;

    private String chatImageUrl;

    private boolean group;

    private Long createdById;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private MessageResponse lastMessage;

    private long unreadCount;

    private List<ChatParticipantResponse> participants;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getChatName() {
        return chatName;
    }

    public void setChatName(String chatName) {
        this.chatName = chatName;
    }

    public String getChatImageUrl() {
        return chatImageUrl;
    }

    public void setChatImageUrl(String chatImageUrl) {
        this.chatImageUrl = chatImageUrl;
    }

    public boolean isGroup() {
        return group;
    }

    public void setGroup(boolean group) {
        this.group = group;
    }

    public Long getCreatedById() {
        return createdById;
    }

    public void setCreatedById(Long createdById) {
        this.createdById = createdById;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public MessageResponse getLastMessage() {
        return lastMessage;
    }

    public void setLastMessage(MessageResponse lastMessage) {
        this.lastMessage = lastMessage;
    }

    public long getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(long unreadCount) {
        this.unreadCount = unreadCount;
    }

    public List<ChatParticipantResponse> getParticipants() {
        return participants;
    }

    public void setParticipants(List<ChatParticipantResponse> participants) {
        this.participants = participants;
    }
}
