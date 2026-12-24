package com.voicemodulator.exception;

/**
 * Thrown when an operation is valid in form but forbidden by state,
 * e.g. editing a built-in preset or deleting the last remaining profile.
 */
public class OperationNotAllowedException extends VoiceModException {

    private static final long serialVersionUID = 1L;

    public OperationNotAllowedException(String message) {
        super(message);
    }
}
