package com.voicemodulator.exception;

/** Wraps low-level persistence failures (SQLException etc.) so they don't leak upward. */
public class DatabaseException extends VoiceModException {

    private static final long serialVersionUID = 1L;

    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
    }

    public DatabaseException(String message) {
        super(message);
    }
}
