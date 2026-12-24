package com.voicemodulator.audio;

/** Conversions between 16-bit signed little-endian PCM bytes and float samples in [-1, 1]. */
public final class PcmConverter {

    private static final float SCALE = 32768f;

    private PcmConverter() {
    }

    /** @return number of samples written to {@code dst} ({@code byteCount / 2}) */
    public static int toFloats(byte[] src, int byteCount, float[] dst) {
        int samples = byteCount / 2;
        for (int i = 0, b = 0; i < samples; i++, b += 2) {
            short s = (short) ((src[b] & 0xFF) | (src[b + 1] << 8));
            dst[i] = s / SCALE;
        }
        return samples;
    }

    /** Writes {@code count} samples as 16-bit LE, hard-clipping to the valid range. */
    public static void toBytes(float[] src, int count, byte[] dst) {
        for (int i = 0, b = 0; i < count; i++, b += 2) {
            int s = Math.round(src[i] * SCALE);
            if (s > Short.MAX_VALUE) {
                s = Short.MAX_VALUE;
            } else if (s < Short.MIN_VALUE) {
                s = Short.MIN_VALUE;
            }
            dst[b] = (byte) s;
            dst[b + 1] = (byte) (s >> 8);
        }
    }

    /** Scales 16-bit LE PCM in place (any channel count), with clipping. */
    public static void scale16(byte[] buf, int byteCount, double gain) {
        if (gain == 1.0) {
            return;
        }
        for (int b = 0; b + 1 < byteCount; b += 2) {
            short s = (short) ((buf[b] & 0xFF) | (buf[b + 1] << 8));
            long v = Math.round(s * gain);
            if (v > Short.MAX_VALUE) {
                v = Short.MAX_VALUE;
            } else if (v < Short.MIN_VALUE) {
                v = Short.MIN_VALUE;
            }
            buf[b] = (byte) v;
            buf[b + 1] = (byte) (v >> 8);
        }
    }

    /** Peak absolute amplitude of the first {@code count} samples. */
    public static float peak(float[] samples, int count) {
        float peak = 0f;
        for (int i = 0; i < count; i++) {
            float a = Math.abs(samples[i]);
            if (a > peak) {
                peak = a;
            }
        }
        return peak;
    }
}
