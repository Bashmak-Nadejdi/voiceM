package com.voicemodulator.audio;

import com.voicemodulator.model.AppSettings;

import java.util.Objects;

/**
 * Parameters for starting the voice engine.
 *
 * @param inputDevice   microphone device name, {@code null} = system default
 * @param outputDevice  where the processed voice goes — typically a virtual audio cable
 *                      that chat apps use as their microphone; {@code null} = system default
 * @param monitor       also play the processed voice on the default output ("hear myself")
 * @param sampleRate    Hz
 * @param bufferFrames  frames per processing block (latency vs. stability)
 * @param bypass        pass the voice through unprocessed (live-switchable)
 * @param outputVolume  0..1 (live-switchable)
 */
public record VoiceEngineConfig(String inputDevice, String outputDevice, boolean monitor, float sampleRate,
                                int bufferFrames, boolean bypass, double outputVolume) {

    public static VoiceEngineConfig from(AppSettings s) {
        return new VoiceEngineConfig(s.getInputDeviceName(), s.getOutputDeviceName(), s.isMonitorEnabled(),
                s.getSampleRate(), s.getBufferSize(), !s.isVoiceChangerEnabled(), s.getMasterVolume());
    }

    /** True if switching from this config to {@code other} needs the audio lines to be reopened. */
    public boolean requiresRestart(VoiceEngineConfig other) {
        return !Objects.equals(inputDevice, other.inputDevice)
                || !Objects.equals(outputDevice, other.outputDevice)
                || monitor != other.monitor
                || sampleRate != other.sampleRate
                || bufferFrames != other.bufferFrames;
    }
}
