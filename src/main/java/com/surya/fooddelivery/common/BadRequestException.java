package com.surya.fooddelivery.common;

/** Thrown when the request breaks a business rule. Turned into HTTP 400 by GlobalExceptionHandler. */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
