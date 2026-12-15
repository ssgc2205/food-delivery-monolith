package com.surya.fooddelivery.common;

/** Thrown when something doesn't exist. Turned into HTTP 404 by GlobalExceptionHandler. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
