package com.mjpascual.fileguard.exception;

/** The request is well formed but its CSV or schema cannot be validated. */
public class InvalidInputException extends RuntimeException {

    public InvalidInputException(String message) {
        super(message);
    }

    public InvalidInputException(String message, Throwable cause) {
        super(message, cause);
    }
}
