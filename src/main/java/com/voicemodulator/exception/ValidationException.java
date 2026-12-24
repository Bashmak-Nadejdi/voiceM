package com.voicemodulator.exception;

import java.util.List;

/**
 * Thrown when user input or entity state violates a business rule.
 * Carries every violation found, so the UI can show them all at once.
 */
public class ValidationException extends VoiceModException {

    private static final long serialVersionUID = 1L;

    private final transient List<String> violations;

    public ValidationException(String message) {
        this(List.of(message));
    }

    public ValidationException(List<String> violations) {
        super("Validation failed: " + String.join("; ", violations));
        this.violations = List.copyOf(violations);
    }

    public List<String> getViolations() {
        return violations;
    }
}
