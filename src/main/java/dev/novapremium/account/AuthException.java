package dev.novapremium.account;

/** A login problem that is safe to show to the player (bad token, declined consent, ...). */
public class AuthException extends Exception {
    public AuthException(String message) {
        super(message);
    }

    public AuthException(String message, Throwable cause) {
        super(message, cause);
    }
}
