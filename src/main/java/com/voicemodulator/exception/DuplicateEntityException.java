package com.voicemodulator.exception;

/** Thrown when a uniqueness rule would be broken (profile name, preset name, hotkey...). */
public class DuplicateEntityException extends VoiceModException {

    private static final long serialVersionUID = 1L;

    public DuplicateEntityException(String message) {
        super(message);
    }

    public DuplicateEntityException(String message, Throwable cause) {
        super(message, cause);
    }
}
