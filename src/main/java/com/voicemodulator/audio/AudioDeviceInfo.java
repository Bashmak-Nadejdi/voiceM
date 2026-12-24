package com.voicemodulator.audio;

/**
 * An audio device as presented to the user.
 *
 * @param name      unique device name — the value stored in settings
 * @param direction whether it captures (microphone) or plays (speakers, virtual cable)
 */
public record AudioDeviceInfo(String name, String description, String vendor, Direction direction) {

    public enum Direction { INPUT, OUTPUT }

    @Override
    public String toString() {
        return name + (description == null || description.isBlank() ? "" : " — " + description);
    }
}
