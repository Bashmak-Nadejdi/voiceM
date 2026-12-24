package com.voicemodulator.exception;

/** Encryption or decryption failed, or the session is already closed. */
public class SecurityFailureException extends VoiceModException {

    private static final long serialVersionUID = 1L;

    public SecurityFailureException(String message) {
        super(message);
    }

    public SecurityFailureException(String message, Throwable cause) {
        super(message, cause);
    }
}