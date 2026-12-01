package com.krillion.common;

/** The caller is doing something too often or too many times (HTTP 429). */
public class TooManyRequestsException extends RuntimeException {

    public TooManyRequestsException(String message) {
        super(message);
    }
}
