package com.whatsapp.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Request payload containing phone numbers from a client's address book to match registered users.
 */
public class ContactSyncRequest {

    @NotEmpty(message = "Phone numbers list cannot be empty")
    private List<String> phones;

    public List<String> getPhones() {
        return phones;
    }

    public void setPhones(List<String> phones) {
        this.phones = phones;
    }
}
