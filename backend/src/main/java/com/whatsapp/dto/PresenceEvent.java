package com.whatsapp.dto;

import java.time.LocalDateTime;

/**
 * Real-time presence event broadcast when a user comes online or disconnects.
 */
public class PresenceEvent {

    private Long userId;

    private String email;

    private boolean online;

    private LocalDateTime lastSeen;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public boolean isOnline() {
        return online;
    }

    public void setOnline(boolean online) {
        this.online = online;
    }

    public LocalDateTime getLastSeen() {
        return lastSeen;
    }

    public void setLastSeen(LocalDateTime lastSeen) {
        this.lastSeen = lastSeen;
    }
}
