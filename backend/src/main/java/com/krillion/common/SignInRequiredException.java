package com.krillion.common;

/**
 * The request names a player that belongs to an account, without being logged in as it
 * (HTTP 401, code ACCOUNT_SIGN_IN_REQUIRED). The browser should sign in, or start over
 * as a new anonymous player.
 */
public class SignInRequiredException extends RuntimeException {

    public SignInRequiredException(String message) {
        super(message);
    }
}
