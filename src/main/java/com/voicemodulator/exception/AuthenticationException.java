package com.voicemodulator.exception;

/** Login refused: wrong name or password, or the account is temporarily locked. */
public class AuthenticationException extends VoiceModException {

    private static final long serialVersionUID = 1L;

    public AuthenticationException(String message) {
        super(message);
    }
}