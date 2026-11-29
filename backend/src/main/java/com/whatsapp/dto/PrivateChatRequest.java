package com.whatsapp.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload to open or create a 1-to-1 private chat with another user.
 */
public class PrivateChatRequest {

    @NotNull(message = "Target user ID is required")
    private Long targetUserId;

    public Long getTargetUserId() {
        return targetUserId;
    }

    public void setTargetUserId(Long targetUserId) {
        this.targetUserId = targetUserId;
    }
}
