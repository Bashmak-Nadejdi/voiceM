package com.voicemodulator.audio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PcmConverterTest {

    @Test
    void toFloatsReadsLittleEndianSamplesAndIgnoresIncompleteByte() {
        byte[] source = {0x34, 0x12, (byte) 0xFE, (byte) 0xFF, 0x7F};
        float[] destination = {0f, 0f, 0.75f};

        int samplesWritten = PcmConverter.toFloats(source, source.length, destination);

        assertEquals(2, samplesWritten);
        assertEquals(0x1234 / 32768f, destination[0]);
        assertEquals(-2 / 32768f, destination[1]);
        assertEquals(0.75f, destination[2], "data beyond the decoded prefix is untouched");
    }

    @Test
    void toBytesWritesOnlyRequestedPrefixInLittleEndianOrder() {
        float[] source = {0.5f, -0.5f, 0.75f};
        byte[] destination = {9, 9, 9, 9, 9, 9};

        PcmConverter.toBytes(source, 2, destination);

        assertEquals(0x00, destination[0] & 0xFF);
        assertEquals(0x40, destination[1] & 0xFF);
        assertEquals(0x00, destination[2] & 0xFF);
        assertEquals(0xC0, destination[3] & 0xFF);
        assertEquals(9, destination[4]);
        assertEquals(9, destination[5]);
    }

    @Test
    void scale16AppliesGainToCompleteSamplesAndPreservesUnprocessedBytes() {
        byte[] pcm = {(byte) 0xFF, 0x7F, 0x00, (byte) 0x80, 0x55, 0x66};

        PcmConverter.scale16(pcm, 5, 0.5);

        assertEquals(0x00, pcm[0] & 0xFF);
        assertEquals(0x40, pcm[1] & 0xFF);
        assertEquals(0x00, pcm[2] & 0xFF);
        assertEquals(0xC0, pcm[3] & 0xFF);
        assertEquals(0x55, pcm[4] & 0xFF);
        assertEquals(0x66, pcm[5] & 0xFF);
    }

    @Test
    void peakUsesAbsoluteValuesAndReturnsZeroForAnEmptyPrefix() {
        float[] samples = {0.25f, -0.75f, 1f};

        assertEquals(0f, PcmConverter.peak(samples, 0));
        assertEquals(0.75f, PcmConverter.peak(samples, 2));
    }
}