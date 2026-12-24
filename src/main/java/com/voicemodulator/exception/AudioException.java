package com.voicemodulator.exception;

/** Audio subsystem failures: device unavailable, unsupported format, unreadable file... */
public class AudioException extends VoiceModException {

    private static final long serialVersionUID = 1L;

    public AudioException(String message) {
        super(message);
    }

    public AudioException(String message, Throwable cause) {
        super(message, cause);
    }
}
