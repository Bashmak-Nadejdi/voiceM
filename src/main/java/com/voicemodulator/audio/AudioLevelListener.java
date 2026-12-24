package com.voicemodulator.audio;

/**
 * Receives peak levels (0..1) once per processed audio block — for VU meters.
 * Called on the audio thread: implementations must return quickly.
 */
@FunctionalInterface
public interface AudioLevelListener {
    void onLevels(float inputPeak, float outputPeak);
}
