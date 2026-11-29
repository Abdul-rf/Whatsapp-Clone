package com.whatsapp.exception;

/**
 * Thrown when a client request violates a business rule or contains invalid semantic arguments.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
