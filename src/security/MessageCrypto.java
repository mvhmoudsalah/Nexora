package security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM for message content. Stored form: "enc:v1:" + base64(iv | ciphertext | tag).
 * The key comes from the MESSAGE_KEY environment variable (base64 of 32 random bytes).
 */
public final class MessageCrypto {

    public static final String PREFIX = "enc:v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RNG = new SecureRandom();
    private static SecretKeySpec key;

    private MessageCrypto() { }

    /** Call at startup so a missing or wrong-sized key stops the server immediately. */
    public static synchronized SecretKeySpec key() {
        if (key == null) {
            String value = System.getenv("MESSAGE_KEY");
            if (value == null || value.isBlank()) {
                throw new IllegalStateException("MESSAGE_KEY environment variable is missing.");
            }
            byte[] bytes = Base64.getDecoder().decode(value.trim());
            if (bytes.length != 32) {
                throw new IllegalStateException("MESSAGE_KEY must be 32 bytes, base64 encoded.");
            }
            key = new SecretKeySpec(bytes, "AES");
        }
        return key;
    }

    /** The conversation and sender are authenticated, so a row cannot be moved to another chat or user. */
    public static String encrypt(String plain, int conversationId, int senderId) {
        try {
            byte[] iv = new byte[IV_BYTES];
            RNG.nextBytes(iv);                       // new IV for every message
            byte[] data = cipher(Cipher.ENCRYPT_MODE, iv, conversationId, senderId)
                    .doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = Arrays.copyOf(iv, IV_BYTES + data.length);
            System.arraycopy(data, 0, out, IV_BYTES, data.length);
            return PREFIX + Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not encrypt the message.", e);
        }
    }

    /** Old unencrypted rows (no prefix) are returned unchanged. */
    public static String decrypt(String stored, int conversationId, int senderId) {
        if (!stored.startsWith(PREFIX)) {
            return stored;
        }
        try {
            byte[] in = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            byte[] iv = Arrays.copyOf(in, IV_BYTES);
            byte[] plain = cipher(Cipher.DECRYPT_MODE, iv, conversationId, senderId)
                    .doFinal(in, IV_BYTES, in.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return "[This message cannot be decrypted]";   // wrong key or damaged data
        }
    }

    private static Cipher cipher(int mode, byte[] iv, int conversationId, int senderId)
            throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, key(), new GCMParameterSpec(TAG_BITS, iv));
        c.updateAAD((conversationId + ":" + senderId).getBytes(StandardCharsets.UTF_8));
        return c;
    }
}