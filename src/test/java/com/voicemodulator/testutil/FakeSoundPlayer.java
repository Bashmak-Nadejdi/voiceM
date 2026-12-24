package com.voicemodulator.testutil;

import com.voicemodulator.audio.PlaybackHandle;
import com.voicemodulator.audio.SoundPlayer;
import com.voicemodulator.exception.AudioException;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Records play requests instead of producing sound. */
public class FakeSoundPlayer implements SoundPlayer {

    public record Play(Path file, double volume, String device) {
    }

    public final List<Play> plays = new ArrayList<>();
    public int stopAllCalls;
    public boolean closed;
    /** When set, play() to this device throws, to simulate an unavailable device. */
    public String failingDevice;

    @Override
    public PlaybackHandle play(Path file, double volume, String outputDevice) {
        if (failingDevice != null && failingDevice.equals(String.valueOf(outputDevice))) {
            throw new AudioException("Simulated failure on " + outputDevice);
        }
        plays.add(new Play(file, volume, outputDevice));
        return PlaybackHandle.completed(file.getFileName().toString());
    }

    @Override
    public void stopAll() {
        stopAllCalls++;
    }

    @Override
    public int activeCount() {
        return 0;
    }

    @Override
    public void close() {
        closed = true;
    }
}
