package com.voicemodulator.audio;

import com.voicemodulator.audio.dsp.AudioEffect;

import java.util.Optional;

/**
 * Real-time voice processing: microphone → effect chain → output device.
 * Effect, bypass and volume can be changed while running without glitches
 * or reopening devices.
 */
public interface VoiceEngine extends AutoCloseable {

    /** Opens the devices and starts processing; restarts if already running. */
    void start(VoiceEngineConfig config);

    void stop();

    boolean isRunning();

    Optional<VoiceEngineConfig> currentConfig();

    /** Swaps the effect applied to the voice (takes effect on the next audio block). */
    void setEffect(AudioEffect effect);

    AudioEffect currentEffect();

    void setBypass(boolean bypass);

    void setOutputVolume(double volume);

    void setLevelListener(AudioLevelListener listener);

    @Override
    default void close() {
        stop();
    }
}
