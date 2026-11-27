package app.androidfarming;

import java.io.ByteArrayOutputStream;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Login codes for the user's own accounts (RFC 6238 time-based codes: HMAC-SHA1, 6 digits, every 30 seconds).
 * Only the standard setup key (base32) or an otpauth:// link with the standard settings is accepted.
 */
final class Totp {
    static final int DIGITS = 6;
    static final long PERIOD_S = 30L;
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Totp() {
    }

    /** The clean base32 key from what the user pasted, or null when it is not a usable key. */
    static String normalize(String input) {
        if (input == null) {
            return null;
        }
        String text = input.trim();
        if (text.length() == 0) {
            return null;
        }
        if (text.regionMatches(true, 0, "otpauth://", 0, 10)) {
            int query = text.indexOf('?');
            if (query < 0) {
                return null;
            }
            String secret = null;
            for (String part : text.substring(query + 1).split("&")) {
                int eq = part.indexOf('=');
                if (eq < 0) {
                    continue;
                }
                String name = part.substring(0, eq).toLowerCase(Locale.ROOT);
                String value = decode(part.substring(eq + 1));
                if (value == null) {
                    return null;
                }
                if ("secret".equals(name)) {
                    secret = value;
                } else if ("algorithm".equals(name) && !"SHA1".equalsIgnoreCase(value)) {
                    return null;
                } else if ("digits".equals(name) && !"6".equals(value)) {
                    return null;
                } else if ("period".equals(name) && !"30".equals(value)) {
                    return null;
                }
            }
            if (secret == null) {
                return null;
            }
            text = secret;
        }
        String clean = text.replace(" ", "").replace("-", "").toUpperCase(Locale.ROOT);
        while (clean.endsWith("=")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        if (clean.length() < 8) {
            return null;
        }
        try {
            if (base32Decode(clean).length == 0) {
                return null;
            }
        } catch (IllegalArgumentException e) {
            return null;
        }
        return clean;
    }

    /** The key with only its last four characters visible, for display. */
    static String masked(String key) {
        if (key == null || key.length() <= 4) {
            return "••••";
        }
        return "••••" + key.substring(key.length() - 4);
    }

    /** The 6-digit code for this key at the given time. */
    static String code(String key, long timeMs) throws GeneralSecurityException {
        long counter = (timeMs / 1000L) / PERIOD_S;
        byte[] message = ByteBuffer.allocate(8).putLong(counter).array();
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(base32Decode(key), "HmacSHA1"));
        byte[] hash = mac.doFinal(message);
        int offset = hash[hash.length - 1] & 0x0f;
        int binary = ((hash[offset] & 0x7f) << 24)
                | ((hash[offset + 1] & 0xff) << 16)
                | ((hash[offset + 2] & 0xff) << 8)
                | (hash[offset + 3] & 0xff);
        int otp = binary % 1000000;
        return String.format(Locale.US, "%06d", otp);
    }

    /** Seconds left before the current code changes (1 to 30). */
    static int secondsLeft(long timeMs) {
        return (int) (PERIOD_S - ((timeMs / 1000L) % PERIOD_S));
    }

    /** Groups the code as "123 456" so it is easy to read and type. */
    static String grouped(String code) {
        if (code == null || code.length() != DIGITS) {
            return code;
        }
        return code.substring(0, 3) + " " + code.substring(3);
    }

    static byte[] base32Decode(String text) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = Character.toUpperCase(text.charAt(i));
            if (c == '=') {
                break;
            }
            int value = ALPHABET.indexOf(c);
            if (value < 0) {
                throw new IllegalArgumentException("not a base32 character");
            }
            buffer = ((buffer << 5) | value) & 0xFFFF;
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                out.write((buffer >> bits) & 0xFF);
            }
        }
        return out.toByteArray();
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }
}
