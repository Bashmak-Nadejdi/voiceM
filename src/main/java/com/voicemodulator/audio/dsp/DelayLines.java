package com.voicemodulator.audio.dsp;

/** Helpers for circular delay buffers. */
final class DelayLines {

    private DelayLines() {
    }

    /**
     * Reads {@code delay} samples behind {@code writePos} (the sample just written) with linear
     * interpolation. {@code delay} must be less than {@code line.length - 1}.
     */
    static float read(float[] line, int writePos, float delay) {
        int n = line.length;
        float readPos = writePos - delay;
        while (readPos < 0) {
            readPos += n;
        }
        int i0 = (int) readPos;
        int i1 = i0 + 1 == n ? 0 : i0 + 1;
        float frac = readPos - i0;
        return line[i0] * (1f - frac) + line[i1] * frac;
    }
}
