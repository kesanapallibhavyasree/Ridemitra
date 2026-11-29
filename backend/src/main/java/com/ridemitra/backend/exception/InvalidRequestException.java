package com.ridemitra.backend.exception;

/**
 * Exception thrown when client-supplied request data fails domain or input rules (HTTP 400).
 */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
