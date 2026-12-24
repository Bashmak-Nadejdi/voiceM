package com.voicemodulator.audio;

import java.nio.file.Path;

/** Plays sound files asynchronously; several sounds may overlap. */
public interface SoundPlayer extends AutoCloseable {

    /**
     * Starts playing a file and returns immediately.
     *
     * @param volume       0..1
     * @param outputDevice device name, {@code null} = system default
     * @throws com.voicemodulator.exception.AudioException if the file can't be decoded or the device opened
     */
    PlaybackHandle play(Path file, double volume, String outputDevice);

    void stopAll();

    int activeCount();

    @Override
    void close();
}
