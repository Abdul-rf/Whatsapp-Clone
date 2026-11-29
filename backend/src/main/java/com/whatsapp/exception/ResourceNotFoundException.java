package com.whatsapp.exception;

/**
 * Thrown when a requested domain resource (such as a chat or message) does not exist.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
