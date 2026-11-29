package com.whatsapp.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Request payload to add one or more users to an existing group chat.
 */
public class AddParticipantsRequest {

    @NotEmpty(message = "Participant IDs cannot be empty")
    private List<Long> participantIds;

    public List<Long> getParticipantIds() {
        return participantIds;
    }

    public void setParticipantIds(List<Long> participantIds) {
        this.participantIds = participantIds;
    }
}
