package com.voicemodulator.security;

import com.voicemodulator.exception.SecurityFailureException;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

/** PBKDF2-HMAC-SHA256: turns a password and a salt into 32 bytes, slowly on purpose. */
final class PasswordHasher {

    static final int SALT_BYTES = 16;
    static final int DEFAULT_ITERATIONS = 600_000;
    private static final int OUTPUT_BITS = 256;

    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() {
    }

    static byte[] newSalt() {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        return salt;
    }

    static byte[] derive(char[] password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, OUTPUT_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new SecurityFailureException("PBKDF2 недоступен в этой версии Java", e);
        } finally {
            spec.clearPassword();
        }
    }
}