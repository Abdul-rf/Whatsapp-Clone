package com.whatsapp.dto;

/**
 * Ephemeral WebSocket event indicating whether a user is typing in a chat.
 */
public class TypingEvent {

    private Long chatId;

    private Long userId;

    private String userName;

    private boolean typing;

    public Long getChatId() {
        return chatId;
    }

    public void setChatId(Long chatId) {
        this.chatId = chatId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public boolean isTyping() {
        return typing;
    }

    public void setTyping(boolean typing) {
        this.typing = typing;
    }
}
