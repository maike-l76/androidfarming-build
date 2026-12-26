package app.androidfarming;

import android.content.Context;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebStorage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/* loaded from: classes.dex */
public final class SessionManager {
    private static final long ONE_YEAR = 31536000;
    private static int generation;

    private SessionManager() {
    }

    public static String capture() {
        return capture(Platform.FACEBOOK);
    }

    public static String capture(Platform platform) {
        return captureFrom(CookieManager.getInstance(), platform);
    }

    /** Reads the login from the given cookie jar (an account's own jar, see ProfileWebs.jarFor). */
    public static String captureFrom(CookieManager cookieManager, Platform platform) {
        // Write pending cookies to disk first, so the newest login survives if the app is closed right after.
        cookieManager.flush();
        LinkedHashMap<String, String> linkedHashMap = new LinkedHashMap<>();
        for (String str : platform.readUrls) {
            String cookie = cookieManager.getCookie(str);
            if (cookie != null) {
                String[] split = cookie.split(";");
                for (String str2 : split) {
                    int indexOf = str2.indexOf(61);
                    if (indexOf > 0) {
                        String trim = str2.substring(0, indexOf).trim();
                        String cookieValue = str2.substring(indexOf + 1).trim();
                        if (allowedCookie(platform, trim) && safeCookieValue(cookieValue)) {
                            linkedHashMap.put(trim, cookieValue);
                        }
                    }
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : linkedHashMap.entrySet()) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return sb.toString();
    }

    static String withPage(String str, String str2) {
        String base = withoutPage(str);
        return (base.length() > 0 ? base + "; " : "") + "i_user=" + str2;
    }

    /** Cookies without the page selector (i_user): the plain login of the main account. */
    static String withoutPage(String str) {
        StringBuilder sb = new StringBuilder();
        if (str != null) {
            for (String part : str.split(";")) {
                int idx = part.indexOf(61);
                if (idx > 0 && !part.substring(0, idx).trim().equals("i_user")) {
                    if (sb.length() > 0) {
                        sb.append("; ");
                    }
                    sb.append(part.trim());
                }
            }
        }
        return sb.toString();
    }

    public static String value(String str, String str2) {
        if (str == null) {
            return null;
        }
        for (String str3 : str.split(";")) {
            int indexOf = str3.indexOf(61);
            if (indexOf > 0 && str3.substring(0, indexOf).trim().equals(str2)) {
                return str3.substring(indexOf + 1).trim();
            }
        }
        return null;
    }

    public static void restore(String str, Runnable runnable) {
        // No account (str == null) means a full reset of the shared store; a login means Facebook.
        restore(str == null ? null : Platform.FACEBOOK, str, runnable);
    }

    public static void restore(final Platform platform, final String str, final Runnable runnable) {
        restore(CookieManager.getInstance(), platform, str, runnable);
    }

    /** Restores into the given jar: an account's own profile jar, so other accounts' cookies are left alone. */
    public static void restore(final CookieManager jar, final Platform platform, final String str, final Runnable runnable) {
        final CookieManager cookieManager = jar;
        final int i = generation + 1;
        generation = i;
        final boolean[] applied = new boolean[1];
        final Runnable apply = new Runnable() {
            @Override
            public void run() {
                if (applied[0]) {
                    return;
                }
                applied[0] = true;
                // The page opens only after every cookie is really in the browser. Writing is asynchronous:
                // a page that loads before that sees a logged-out browser and bounces to login (the redirect loop).
                final Runnable finish = new Runnable() {
                    @Override
                    public void run() {
                        cookieManager.flush();
                        // Only a full reset (no account) clears the shared storage; one account's restore never touches the others.
                        if (platform == null) {
                            try {
                                WebStorage.getInstance().deleteAllData();
                            } catch (Throwable ignored) {
                            }
                        }
                        if (runnable != null) {
                            runnable.run();
                        }
                    }
                };
                if (str == null) {
                    finish.run();
                    return;
                }
                SessionManager.writeCookies(cookieManager, platform, str, new Runnable() {
                    @Override
                    public void run() {
                        // Check the login really landed in the browser; if not, write it once more before the page opens.
                        if (platform.loggedIn(str) && !platform.loggedIn(captureFrom(cookieManager, platform))) {
                            SessionManager.writeCookies(cookieManager, platform, str, finish);
                        } else {
                            finish.run();
                        }
                    }
                });
            }
        };
        if (platform == null) {
            cookieManager.removeAllCookies(new ValueCallback<Boolean>() { // from class: app.androidfarming.SessionManager.1
                @Override // android.webkit.ValueCallback
                public void onReceiveValue(Boolean bool) {
                    if (i == SessionManager.generation) {
                        apply.run();
                    }
                }
            });
        } else {
            // One account's login is written over its own cookies only; other windows keep theirs.
            apply.run();
        }
        // Watchdog: if the cookie callback never arrives, the saved login is still written and the page still opens.
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (i == SessionManager.generation) {
                    apply.run();
                }
            }
        }, 2500L);
    }

    /**
     * Opens an account's own jar with its login. Facebook rotates the cookies of a live login, so a jar that
     * is already signed in as this user is kept. The saved copy is written only when the jar is signed out,
     * holds another user or page, or the saved token changed since this jar last saw it (a new sign-in).
     */
    public static void restoreIfNeeded(Context context, String accountId, Platform platform, String saved, Runnable done) {
        if (accountId != null && ProfileWebs.supported() && saved != null) {
            String live = captureFrom(ProfileWebs.jarFor(accountId), platform);
            String savedToken = value(saved, platform.tokenCookie);
            String seen = syncPrefs(context).getString(accountId, null);
            markSynced(context, accountId, platform, saved);
            if (savedToken != null && value(live, platform.tokenCookie) != null && platform.loggedIn(live)
                    && sameUser(live, saved)
                    && java.util.Objects.equals(value(live, "i_user"), value(saved, "i_user"))
                    && (seen == null || seen.equals(savedToken))) {
                done.run();
                return;
            }
        }
        restoreTo(ProfileWebs.jarFor(accountId), platform, saved, done);
    }

    /** Remembers which saved token an account's jar is in step with. */
    public static void markSynced(Context context, String accountId, Platform platform, String cookies) {
        String token = value(cookies, platform.tokenCookie);
        if (accountId != null && token != null) {
            syncPrefs(context).edit().putString(accountId, token).apply();
        }
    }

    private static android.content.SharedPreferences syncPrefs(Context context) {
        return context.getSharedPreferences("jar_sync", Context.MODE_PRIVATE);
    }

    /** Writes every allowed cookie of a saved session into the browser's cookie store. */
    /** Writes an account's saved cookies into the given cookie store (a WebView profile's store). */
    public static void restoreTo(CookieManager cookieManager, Platform platform, String str, final Runnable done) {
        if (str == null || str.isEmpty()) {
            done.run();
            return;
        }
        writeCookies(cookieManager, platform, str, done);
    }

    private static void writeCookies(CookieManager cookieManager, Platform platform, String str, final Runnable done) {
        final java.util.List<String> lines = new java.util.ArrayList<>();
        for (String str2 : str.split(";")) {
            int indexOf = str2.indexOf(61);
            if (indexOf > 0) {
                String trim = str2.substring(0, indexOf).trim();
                String cookieValue = str2.substring(indexOf + 1).trim();
                if (allowedCookie(platform, trim) && safeCookieValue(cookieValue)) {
                    lines.add(trim + "=" + cookieValue + "; Domain=" + platform.domain + "; Path=/; Secure; Max-Age=" + ONE_YEAR + (platform.httpOnly.contains(trim) ? "; HttpOnly" : ""));
                }
            }
        }
        if (lines.isEmpty()) {
            done.run();
            return;
        }
        final int[] left = {lines.size()};
        for (String line : lines) {
            cookieManager.setCookie(platform.writeUrl, line, new ValueCallback<Boolean>() {
                @Override
                public void onReceiveValue(Boolean ok) {
                    left[0]--;
                    if (left[0] == 0) {
                        done.run();
                    }
                }
            });
        }
    }

    /** True when both logins are the same Facebook user (or one of them has no user yet). */
    public static boolean sameUser(String a, String b) {
        String ua = value(a, "c_user");
        String ub = value(b, "c_user");
        return ua == null || ub == null || ua.equals(ub);
    }

    /**
     * True when a new capture would throw away a working session token: the saved login had the token (xs),
     * the new one does not. Such a capture is a half-finished page state, so it must never replace the saved login.
     */
    public static boolean wouldDowngrade(String saved, String fresh) {
        return value(saved, "xs") != null && value(fresh, "xs") == null;
    }

    /**
     * A saved account with a known user id accepts only a capture that explicitly identifies
     * that same user. Missing identity cookies are treated as an incomplete session, not a match.
     */
    public static boolean belongsTo(String capture, Platform platform, String userId) {
        if (userId == null || userId.isEmpty()) {
            return true;
        }
        String live = value(capture, platform.userCookie);
        return live != null && !live.isEmpty() && live.equals(userId);
    }

    /**
     * Cookie values are inserted into Set-Cookie headers during restore. Reject separators,
     * quotes, whitespace and control/non-ASCII characters to prevent header injection.
     */
    private static boolean safeCookieValue(String value) {
        if (value == null || value.isEmpty()) return false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x21 || c > 0x7e || c == '"' || c == ',' || c == ';' || c == 92) {
                return false;
            }
        }
        return true;
    }

    public static boolean allowedCookie(Platform platform, String str) {
        if (str == null || str.length() == 0) {
            return false;
        }
        if (str.equals("i_user") || str.equals(platform.userCookie) || str.equals(platform.tokenCookie)) {
            return true;
        }
        for (String str2 : platform.loginCookies) {
            if (str.equals(str2)) {
                return true;
            }
        }
        if (platform == Platform.FACEBOOK && FB_EXTRA.contains(str)) {
            return true;
        }
        return platform.httpOnly.contains(str);
    }

    // Extra (script-readable) Facebook cookies that keep a saved login looking like the same browser.
    private static final java.util.Set<String> FB_EXTRA = new java.util.HashSet<String>(java.util.Arrays.asList("m_ls", "fbl_st", "wl_cbv", "locale", "wd", "vpd", "dpr"));

    private static File ownerFile(Context context, String str) {
        return new File(context.getFilesDir(), "owner_" + str);
    }

    public static void markOwner(Context context, String str, String str2) {
        try {
            FileOutputStream fileOutputStream = new FileOutputStream(ownerFile(context, str));
            try {
                fileOutputStream.write(str2.getBytes("UTF-8"));
            } finally {
                fileOutputStream.close();
            }
        } catch (Exception e) {
        }
    }

    public static void clearOwner(Context context, String str) {
        ownerFile(context, str).delete();
    }

    /** The browser window that already has this account open, or 0 when none. */
    public static int openInOtherWindow(Context context, String mySlotKey, String accountId) {
        if (accountId == null) {
            return 0;
        }
        for (int n = 1; n <= Popups.SLOTS; n++) {
            String key = "acc" + n;
            if (!key.equals(mySlotKey) && accountId.equals(owner(context, key))) {
                return n;
            }
        }
        return 0;
    }

    /** True when the browser slot was last opened for another account, so its cookies must not be saved to this one. */
    public static boolean ownedByOther(Context context, String slotKey, String accountId) {
        String o = owner(context, slotKey);
        return o != null && accountId != null && !o.equals(accountId);
    }

    private static String owner(Context context, String str) {
        File ownerFile = ownerFile(context, str);
        if (!ownerFile.exists()) {
            return null;
        }
        try {
            FileInputStream fileInputStream = new FileInputStream(ownerFile);
            try {
                byte[] bArr = new byte[64];
                int read = fileInputStream.read(bArr);
                return read <= 0 ? null : new String(bArr, 0, read, "UTF-8");
            } finally {
                fileInputStream.close();
            }
        } catch (Exception e) {
            return null;
        }
    }

    static boolean canResume(Context context, String str, String str2, String str3) {
        return canResume(context, str, str2, str3, Platform.FACEBOOK);
    }

    public static boolean canResume(Context context, String str, String str2, String str3, Platform platform) {
        if (str3 == null || str2 == null || !str2.equals(owner(context, str))) {
            return false;
        }
        // Each account window may use its own WebView profile. Compare against that
        // profile's cookie jar, not the process-wide default jar, or a valid saved
        // login is needlessly restored on every launch.
        String capture = captureFrom(ProfileWebs.jarFor(str2), platform);
        String value = value(str3, platform.userCookie);
        String value2 = value(str3, platform.tokenCookie);
        return value != null && value2 != null && value.equals(value(capture, platform.userCookie)) && value2.equals(value(capture, platform.tokenCookie));
    }
}
