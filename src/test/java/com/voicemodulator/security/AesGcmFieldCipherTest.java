package com.voicemodulator.security;

import com.voicemodulator.exception.SecurityFailureException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AesGcmFieldCipherTest {

    private static AesGcmFieldCipher cipher(int fill) {
        byte[] key = new byte[AesGcmFieldCipher.KEY_BYTES];
        java.util.Arrays.fill(key, (byte) fill);
        return new AesGcmFieldCipher(key);
    }

    @Test
    void roundTripsTextAndNull() {
        AesGcmFieldCipher c = cipher(1);
        String path = "C:\\Музыка\\привет.mp3";
        String stored = c.encrypt(path);
        assertFalse(stored.contains("mp3"));
        assertEquals(path, c.decrypt(stored));
        assertEquals("", c.decrypt(c.encrypt("")));
        assertNull(c.encrypt(null));
        assertNull(c.decrypt(null));
    }

    @Test
    void equalValuesGetDifferentCipherText() {
        AesGcmFieldCipher c = cipher(1);
        assertNotEquals(c.encrypt("same"), c.encrypt("same"));
    }

    @Test
    void rejectsWrongKeyTamperingAndPlainText() {
        String stored = cipher(1).encrypt("secret");
        assertThrows(SecurityFailureException.class, () -> cipher(2).decrypt(stored));
        int i = stored.length() - 6;
        String tampered = stored.substring(0, i) + (stored.charAt(i) == 'A' ? 'B' : 'A') + stored.substring(i + 1);
        assertThrows(SecurityFailureException.class, () -> cipher(1).decrypt(tampered));
        assertThrows(SecurityFailureException.class, () -> cipher(1).decrypt("C:\\plain.wav"));
        assertThrows(SecurityFailureException.class, () -> cipher(1).decrypt("enc1:not base64!"));
        assertThrows(SecurityFailureException.class, () -> cipher(1).decrypt("enc1:AAAA"));
    }

    @Test
    void closedCipherIsUnusable() {
        AesGcmFieldCipher c = cipher(1);
        String stored = c.encrypt("x");
        c.close();
        assertThrows(SecurityFailureException.class, () -> c.decrypt(stored));
        assertThrows(SecurityFailureException.class, () -> c.encrypt("x"));
    }
}