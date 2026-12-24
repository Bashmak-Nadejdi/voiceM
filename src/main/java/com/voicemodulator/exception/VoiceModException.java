package com.voicemodulator.exception;

/**
 * Root of the application's exception hierarchy. Unchecked so that service
 * APIs stay clean; callers (future UI layer) catch this type to show errors.
 */
public class VoiceModException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public VoiceModException(String message) {
        super(message);
    }

    public VoiceModException(String message, Throwable cause) {
        super(message, cause);
    }
}
