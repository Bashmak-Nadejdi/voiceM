package com.voicemodulator.security;

/** A successful login: who is in and the cipher holding the data key. Closing it wipes the key. */
public record Session(String username, AesGcmFieldCipher cipher) implements AutoCloseable {

    @Override
    public void close() {
        cipher.close();
    }
}