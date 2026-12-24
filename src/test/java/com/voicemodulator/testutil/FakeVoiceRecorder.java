package com.voicemodulator.testutil;

import com.voicemodulator.audio.AudioLevelListener;
import com.voicemodulator.audio.PlaybackHandle;
import com.voicemodulator.audio.VoiceRecorder;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** "Records" a 440 Hz tone and remembers what it was asked to play. */
public class FakeVoiceRecorder implements VoiceRecorder {

    public record Record(String device, float sampleRate, int maxSamples) {
    }

    public record Play(float[] samples, float sampleRate, double volume, String device) {
    }

    public final List<Record> records = new ArrayList<>();
    public final List<Play> plays = new ArrayList<>();
    public final List<PlaybackHandle> handles = new ArrayList<>();
    /** When > 0, recording ends after this many samples, as if the user pressed stop. */
    public int stopAfter;

    @Override
    public float[] record(String inputDevice, float sampleRate, int maxSamples, AudioLevelListener levels,
                          BooleanSupplier stop) {
        records.add(new Record(inputDevice, sampleRate, maxSamples));
        int n = stopAfter > 0 ? Math.min(stopAfter, maxSamples) : maxSamples;
        float[] out = new float[n];
        for (int i = 0; i < n; i++) {
            out[i] = (float) (0.5 * Math.sin(2 * Math.PI * 440 * i / sampleRate));
        }
        if (levels != null) {
            levels.onLevels(0.5f, 0f);
        }
        return out;
    }

    @Override
    public PlaybackHandle play(float[] samples, float sampleRate, double volume, String outputDevice) {
        plays.add(new Play(samples, sampleRate, volume, outputDevice));
        PlaybackHandle h = new PlaybackHandle("fake clip", () -> { });
        handles.add(h);
        return h;
    }
}
