package com.voicemodulator.security;

/** Encrypts single database values. Repositories call it when writing and reading sensitive columns. */
public interface FieldCipher {

    /** Returns the value to store; {@code null} stays {@code null}. */
    String encrypt(String plainText);

    /** Reverses {@link #encrypt}; {@code null} stays {@code null}. */
    String decrypt(String stored);

    /** No encryption: only for a database without an account (tests, console smoke test). */
    FieldCipher NONE = new FieldCipher() {
        @Override
        public String encrypt(String plainText) {
            return plainText;
        }

        @Override
        public String decrypt(String stored) {
            return stored;
        }
    };
}