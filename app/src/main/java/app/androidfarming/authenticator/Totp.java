package app.androidfarming.authenticator;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Time-based one-time passwords (RFC 6238 / RFC 4226). Default: HMAC-SHA1, 6 digits, 30-second step.
 * Other digits (6 or 8), algorithms (SHA1, SHA256, SHA512) and periods come from an otpauth:// link.
 * This class has no Android dependency, so it can be checked with plain Java.
 */
public final class Totp {
    public static final int DIGITS = 6;
    public static final long STEP_SECONDS = 30L;
    public static final String DEFAULT_ALGORITHM = "SHA1";

    /** The settings of one code: how many digits, which hash, and how long each code lasts. */
    public static final class Spec {
        String secret;
        String issuer = "";
        String label = "";
        int digits = DIGITS;
        String algorithm = DEFAULT_ALGORITHM;
        int period = (int) STEP_SECONDS;
    }

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Totp() {
    }

    /** Turns a user-typed secret into the raw key bytes. Spaces, dashes and case are ignored. */
    public static byte[] decodeSecret(String secret) {
        if (secret == null) {
            throw new IllegalArgumentException("secret is empty");
        }
        String clean = secret.replace(" ", "").replace("-", "").replace("=", "").toUpperCase(Locale.ROOT);
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("secret is empty");
        }
        // Real keys are 80, 128, 160 or 256 bits (16, 26, 32 or 52 base32 characters). Other lengths are mistyped.
        int n = clean.length();
        if (n != 16 && n != 26 && n != 32 && n != 52) {
            throw new IllegalArgumentException("secret length is not valid");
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
    public static boolean validSecret(String secret) {
        try {
            decodeSecret(secret);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Reads an otpauth://totp/ link. Returns null when the text is not one. Unknown values fall back to defaults. */
    public static Spec parseUri(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (!t.regionMatches(true, 0, "otpauth://totp/", 0, 15)) {
            return null;
        }
        Spec spec = new Spec();
        String rest = t.substring(15);
        int q = rest.indexOf('?');
        String label = q < 0 ? rest : rest.substring(0, q);
        String query = q < 0 ? "" : rest.substring(q + 1);
        spec.label = urlDecode(label);
        for (String part : query.split("&")) {
            int eq = part.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = part.substring(0, eq).toLowerCase(Locale.ROOT);
            String value = urlDecode(part.substring(eq + 1));
            if (key.equals("secret")) {
                spec.secret = value;
            } else if (key.equals("issuer")) {
                spec.issuer = value;
            } else if (key.equals("digits")) {
                spec.digits = "8".equals(value) ? 8 : DIGITS;
            } else if (key.equals("algorithm")) {
                String alg = value.toUpperCase(Locale.ROOT).replace("-", "");
                spec.algorithm = alg.equals("SHA256") || alg.equals("SHA512") ? alg : DEFAULT_ALGORITHM;
            } else if (key.equals("period")) {
                try {
                    int p = Integer.parseInt(value);
                    spec.period = p >= 15 && p <= 120 ? p : (int) STEP_SECONDS;
                } catch (NumberFormatException ignored) {
                    spec.period = (int) STEP_SECONDS;
                }
            }
        }
        if (spec.secret == null || spec.secret.isEmpty()) {
            return null;
        }
        return spec;
    }

    private static String urlDecode(String value) {
        try {
            return java.net.URLDecoder.decode(value.replace("+", "%2B"), "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }

    /** The default code for the given time in milliseconds, zero-padded to 6 digits. */
    public static String code(byte[] key, long timeMillis) {
        return code(key, timeMillis, DIGITS, DEFAULT_ALGORITHM, (int) STEP_SECONDS);
    }

    public static String code(byte[] key, long timeMillis, int digits, String algorithm, int period) {
        return codeForCounter(key, Math.floorDiv(timeMillis / 1000L, (long) period), digits, algorithm);
    }

    public static String codeForCounter(byte[] key, long counter) {
        return codeForCounter(key, counter, DIGITS, DEFAULT_ALGORITHM);
    }

    public static String codeForCounter(byte[] key, long counter, int digits, String algorithm) {
        try {
            String mac = "Hmac" + (algorithm == null ? DEFAULT_ALGORITHM : algorithm);
            Mac hmac = Mac.getInstance(mac);
            hmac.init(new SecretKeySpec(key, mac));
            byte[] hash = hmac.doFinal(ByteBuffer.allocate(8).putLong(counter).array());
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int modulus = digits == 8 ? 100000000 : 1000000;
            int otp = binary % modulus;
            StringBuilder text = new StringBuilder(Integer.toString(otp));
            while (text.length() < digits) {
                text.insert(0, '0');
            }
            return text.toString();
        } catch (Exception e) {
            throw new IllegalStateException("HMAC unavailable", e);
        }
    }

    /** Seconds left before the current code changes, from 1 to 30. */
    public static int secondsLeft(long timeMillis) {
        return secondsLeft(timeMillis, (int) STEP_SECONDS);
    }

    public static int secondsLeft(long timeMillis, int period) {
        long seconds = timeMillis / 1000L;
        return (int) (period - (seconds % period));
    }
}
