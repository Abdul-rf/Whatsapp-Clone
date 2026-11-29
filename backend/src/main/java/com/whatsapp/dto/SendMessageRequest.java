package com.whatsapp.dto;

import com.whatsapp.entity.MessageType;
import jakarta.validation.constraints.Size;

/**
 * Request payload for sending a message inside a chat.
 */
public class SendMessageRequest {

    private String content;

    private MessageType messageType = MessageType.TEXT;

    @Size(max = 500, message = "Media URL cannot exceed 500 characters")
    private String mediaUrl;

    private Long replyToMessageId;

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public MessageType getMessageType() {
        return messageType;
    }

    public void setMessageType(MessageType messageType) {
        this.messageType = messageType;
    }

    public String getMediaUrl() {
        return mediaUrl;
    }

    public void setMediaUrl(String mediaUrl) {
        this.mediaUrl = mediaUrl;
    }

    public Long getReplyToMessageId() {
        return replyToMessageId;
    }

    public void setReplyToMessageId(Long replyToMessageId) {
        this.replyToMessageId = replyToMessageId;
    }
}
