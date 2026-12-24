package com.voicemodulator.security;

import com.voicemodulator.exception.SecurityFailureException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * AES-256-GCM encryption of text values.
 * <p>
 * Stored form: {@code enc1:} + Base64(12-byte random IV + ciphertext + 16-byte tag). Every call uses
 * a new IV, so equal values look different in the database. The tag makes decryption fail if the
 * value was changed or the key is wrong. The key lives only in memory and is wiped by {@link #close()}.
 */
public final class AesGcmFieldCipher implements FieldCipher, AutoCloseable {

    static final String PREFIX = "enc1:";
    static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private static final SecureRandom RANDOM = new SecureRandom();

    private byte[] key;

    /** Takes a copy of the key; the caller should wipe its own array. */
    public AesGcmFieldCipher(byte[] key) {
        if (key.length != KEY_BYTES) {
            throw new IllegalArgumentException("AES-256 needs a 32-byte key");
        }
        this.key = key.clone();
    }

    @Override
    public String encrypt(String plainText) {
        if (plainText == null) {
            return null;
        }
        byte[] iv = new byte[IV_BYTES];
        RANDOM.nextBytes(iv);
        try {
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] out = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
            return PREFIX + Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new SecurityFailureException("Не удалось зашифровать данные", e);
        }
    }

    @Override
    public String decrypt(String stored) {
        if (stored == null) {
            return null;
        }
        if (!stored.startsWith(PREFIX)) {
            throw new SecurityFailureException("Значение в базе не зашифровано или повреждено");
        }
        try {
            byte[] in = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            if (in.length < IV_BYTES + TAG_BITS / 8) {
                throw new SecurityFailureException("Зашифрованное значение повреждено");
            }
            byte[] iv = Arrays.copyOf(in, IV_BYTES);
            byte[] plain = cipher(Cipher.DECRYPT_MODE, iv).doFinal(in, IV_BYTES, in.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new SecurityFailureException("Не удалось расшифровать данные: они повреждены или ключ не подходит", e);
        }
    }

    private synchronized Cipher cipher(int mode, byte[] iv) throws GeneralSecurityException {
        if (key == null) {
            throw new SecurityFailureException("Сеанс завершён, войдите снова");
        }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, iv));
        return c;
    }

    /** Overwrites the key; afterwards nothing can be encrypted or decrypted. */
    @Override
    public synchronized void close() {
        if (key != null) {
            Arrays.fill(key, (byte) 0);
            key = null;
        }
    }
}