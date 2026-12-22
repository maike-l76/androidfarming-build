package app.androidfarming;

import android.security.keystore.KeyGenParameterSpec;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/* loaded from: classes.dex */
public final class SecureStore {
    private static final String ALIAS = "switchly_aes_v1";
    private static final String ENC = "e1:";
    private static final int IV_LEN = 12;
    private static SecretKey cachedKey;

    private SecureStore() {
    }

    public static String protect(String str) {
        if (str == null) {
            throw new IllegalArgumentException("value must not be null");
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(1, key(true));
            byte[] iv = cipher.getIV();
            byte[] doFinal = cipher.doFinal(str.getBytes(StandardCharsets.UTF_8));
            byte[] bArr = new byte[iv.length + doFinal.length];
            System.arraycopy(iv, 0, bArr, 0, iv.length);
            System.arraycopy(doFinal, 0, bArr, iv.length, doFinal.length);
            return ENC + Base64.encodeToString(bArr, 2);
        } catch (Exception e) {
            throw new IllegalStateException("Android Keystore unavailable", e);
        }
    }

    public static String unprotect(String str) {
        // Only encrypted values are accepted. Plain text is never read back, so a stored
        // value cannot be swapped for an unprotected one.
        if (str == null || !str.startsWith(ENC)) {
            return null;
        }
        try {
            // Reading never creates a key: if the key is gone, the data is reported as
            // unreadable instead of being silently replaced by a new key.
            SecretKey key = key(false);
            if (key == null) {
                return null;
            }
            byte[] decode = Base64.decode(str.substring(ENC.length()), 2);
            if (decode.length <= IV_LEN) {
                return null;
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(2, key, new GCMParameterSpec(128, decode, 0, IV_LEN));
            return new String(cipher.doFinal(decode, IV_LEN, decode.length - IV_LEN), StandardCharsets.UTF_8);
        } catch (Exception e) {
            forgetKey(); // a stale handle must not stay cached
            return null;
        }
    }

    /** True when the stored value can be opened on this device right now. */
    public static boolean readable(String str) {
        return unprotect(str) != null;
    }

    /** Synchronized so two threads cannot each create a key and overwrite the other (data sealed with the lost key is gone). */
    private static synchronized SecretKey key(boolean create) throws Exception {
        // Opening the Android Keystore takes tens of milliseconds; the key handle is reused for the whole process.
        if (cachedKey != null) {
            return cachedKey;
        }
        cachedKey = loadKey(create);
        return cachedKey;
    }

    private static SecretKey loadKey(boolean create) throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        Key key = keyStore.getKey(ALIAS, null);
        if (key instanceof SecretKey) {
            return (SecretKey) key;
        }
        if (!create) {
            return null;
        }
        KeyGenerator keyGenerator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        keyGenerator.init(new KeyGenParameterSpec.Builder(ALIAS, 3)
                .setBlockModes("GCM")
                .setEncryptionPaddings("NoPadding")
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build());
        return keyGenerator.generateKey();
    }

    private static synchronized void forgetKey() {
        cachedKey = null;
    }
}
