package app.androidfarming;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Base64;
import java.io.File;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/* loaded from: classes.dex */
final class AppLock {
    private static final String FILE = "switchly_lock";
    static final long GRACE_MS = 60000;
    /** PIN lengths the user can choose from. */
    static final int PIN_LEN_SHORT = 4;
    static final int PIN_LEN = 6;

    private AppLock() {
    }

    private static SharedPreferences sp(Context context) {
        return context.getSharedPreferences(FILE, 4);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static boolean enabled(Context context) {
        return sp(context).getBoolean("on", false) && sp(context).getString("pin", null) != null;
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static boolean biometric(Context context) {
        return sp(context).getBoolean("bio", false);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void setBiometric(Context context, boolean z) {
        sp(context).edit().putBoolean("bio", z).apply();
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static boolean biometricHardware(Context context) {
        PackageManager packageManager = context.getPackageManager();
        return packageManager.hasSystemFeature("android.hardware.fingerprint") || packageManager.hasSystemFeature("android.hardware.biometrics.face") || packageManager.hasSystemFeature("android.hardware.biometrics.iris");
    }

    /**
     * Screen that asks for the saved PIN (or, when no PIN exists yet, makes the user create one).
     * Start it with startActivityForResult: RESULT_OK means the action is approved and the
     * PIN is in LockActivity.EXTRA_PIN.
     */
    static Intent pinIntent(Context context) {
        Intent intent = new Intent(context, LockActivity.class);
        intent.putExtra(LockActivity.MODE, enabled(context) ? LockActivity.CONFIRM : LockActivity.SETUP);
        return intent;
    }

    private static byte[] hash(String str, byte[] bArr) throws Exception {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(str.toCharArray(), bArr, 60000, 256)).getEncoded();
    }

    /** Only 4 or 6 digits are valid; anything else falls back to the 6-digit default. */
    static int clampLength(int n) {
        return n == PIN_LEN_SHORT ? PIN_LEN_SHORT : PIN_LEN;
    }

    /** Length of the PIN that is currently saved (6 when none was chosen). */
    static int pinLength(Context context) {
        return clampLength(sp(context).getInt("len", PIN_LEN));
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    /** Saves the PIN. Returns true only when it was committed; false means the lock is NOT enabled. */
    public static boolean setPin(Context context, String str) {
        try {
            byte[] bArr = new byte[16];
            new SecureRandom().nextBytes(bArr);
            return sp(context).edit().putString("pin", SecureStore.protect(Base64.encodeToString(bArr, 2) + ":" + Base64.encodeToString(hash(str, bArr), 2))).putBoolean("on", true).putInt("fails", 0).putLong("until", 0L).putInt("len", clampLength(str.length())).commit();
        } catch (Exception e) {
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static boolean check(Context context, String str) {
        try {
            String string = sp(context).getString("pin", null);
            if (string == null) {
                return false;
            }
            String stored = SecureStore.unprotect(string);
            String[] split = stored == null ? new String[0] : stored.split(":");
            if (split.length != 2) {
                // Unreadable PIN (for example the key was lost): counts as a failed attempt.
                recordFailure(context);
                return false;
            }
            boolean isEqual = MessageDigest.isEqual(Base64.decode(split[1], 2), hash(str, Base64.decode(split[0], 2)));
            if (isEqual) {
                sp(context).edit().putInt("fails", 0).putLong("until", 0L).apply();
            } else {
                recordFailure(context);
            }
            return isEqual;
        } catch (Exception e) {
            return false;
        }
    }

    private static void recordFailure(Context context) {
        int i = sp(context).getInt("fails", 0) + 1;
        sp(context).edit().putInt("fails", i).putLong("until", i >= 5 ? System.currentTimeMillis() + Math.min(600000L, 30000 << Math.min(i - 5, 5)) : 0L).apply();
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static long lockedForMs(Context context) {
        return Math.max(0L, sp(context).getLong("until", 0L) - System.currentTimeMillis());
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void disable(Context context) {
        sp(context).edit().clear().apply();
    }

    private static File stamp(Context context) {
        return new File(context.getCacheDir(), "lock_ts");
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void touch(Context context) {
        try {
            File stamp = stamp(context);
            if (!stamp.exists()) {
                stamp.createNewFile();
            }
            stamp.setLastModified(System.currentTimeMillis());
        } catch (Exception e) {
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static boolean needsUnlock(Context context) {
        if (!enabled(context)) {
            return false;
        }
        File stamp = stamp(context);
        return !stamp.exists() || System.currentTimeMillis() - stamp.lastModified() > GRACE_MS;
    }

    static boolean rooted() {
        for (String str : new String[]{"/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/sd/xbin/su", "/system/app/Superuser.apk", "/data/local/xbin/su", "/data/local/bin/su", "/su/bin/su"}) {
            if (new File(str).exists()) {
                return true;
            }
        }
        String str2 = Build.TAGS;
        return str2 != null && str2.contains("test-keys");
    }
}
