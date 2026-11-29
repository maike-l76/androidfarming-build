package app.androidfarming;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Time-based one-time passwords (RFC 6238 / RFC 4226): HMAC-SHA1, 6 digits, 30-second step.
 * This class has no Android dependency, so it can be checked with plain Java.
 */
final class Totp {
    static final int DIGITS = 6;
    static final long STEP_SECONDS = 30L;

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Totp() {
    }

    /** Turns a user-typed secret into the raw key bytes. Spaces, dashes and case are ignored. */
    static byte[] decodeSecret(String secret) {
        if (secret == null) {
            throw new IllegalArgumentException("secret is empty");
        }
        String clean = secret.replace(" ", "").replace("-", "").replace("=", "").toUpperCase(Locale.ROOT);
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("secret is empty");
        }
        // Real keys are 80 or 160 bits. Any other length is a truncated or mistyped key: refuse it.
        if (clean.length() != 16 && clean.length() != 32) {
            throw new IllegalArgumentException("secret must be 16 or 32 characters");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (int i = 0; i < clean.length(); i++) {
            int value = ALPHABET.indexOf(clean.charAt(i));
            if (value < 0) {
                throw new IllegalArgumentException("secret has an invalid character");
            }
            buffer = (buffer << 5) | value;
            bits += 5;
            if (bits >= 8) {
                out.write((buffer >> (bits - 8)) & 0xFF);
                bits -= 8;
            }
        }
        byte[] key = out.toByteArray();
        if (key.length < 10) {
            throw new IllegalArgumentException("secret is too short");
        }
        return key;
    }

    /** True when the text can be used as a secret key. */
    static boolean validSecret(String secret) {
        try {
            decodeSecret(secret);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** The code for the given time in milliseconds, zero-padded to 6 digits. */
    static String code(byte[] key, long timeMillis) {
        return codeForCounter(key, Math.floorDiv(timeMillis / 1000L, STEP_SECONDS));
    }

    static String codeForCounter(byte[] key, long counter) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array());
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int otp = binary % (int) Math.pow(10, DIGITS);
            StringBuilder text = new StringBuilder(Integer.toString(otp));
            while (text.length() < DIGITS) {
                text.insert(0, '0');
            }
            return text.toString();
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA1 unavailable", e);
        }
    }

    /** Seconds left before the current code changes, from 1 to 30. */
    static int secondsLeft(long timeMillis) {
        long seconds = timeMillis / 1000L;
        return (int) (STEP_SECONDS - (seconds % STEP_SECONDS));
    }
}
