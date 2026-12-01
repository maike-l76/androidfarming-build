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
        CookieManager cookieManager = CookieManager.getInstance();
        LinkedHashMap<String, String> linkedHashMap = new LinkedHashMap<>();
        for (String str : platform.readUrls) {
            String cookie = cookieManager.getCookie(str);
            if (cookie != null) {
                String[] split = cookie.split(";");
                for (String str2 : split) {
                    int indexOf = str2.indexOf(61);
                    if (indexOf > 0) {
                        String trim = str2.substring(0, indexOf).trim();
                        if (allowedCookie(platform, trim)) {
                            linkedHashMap.put(trim, str2.substring(indexOf + 1).trim());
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
        restore(Platform.FACEBOOK, str, runnable);
    }

    public static void restore(final Platform platform, final String str, final Runnable runnable) {
        final CookieManager cookieManager = CookieManager.getInstance();
        final int i = generation + 1;
        generation = i;
        cookieManager.removeAllCookies(new ValueCallback<Boolean>() { // from class: app.androidfarming.SessionManager.1
            @Override // android.webkit.ValueCallback
            public void onReceiveValue(Boolean bool) {
                if (i == SessionManager.generation) {
                    if (str != null) {
                        for (String str2 : str.split(";")) {
                            int indexOf = str2.indexOf(61);
                            if (indexOf > 0 && SessionManager.allowedCookie(platform, str2.substring(0, indexOf).trim())) {
                                String trim = str2.substring(0, indexOf).trim();
                                String val = str2.substring(indexOf + 1).trim();
                                if (!SessionManager.safeToken(trim) || !SessionManager.safeToken(val) || !platform.writeUrl.startsWith("https://")) {
                                    continue;
                                }
                                cookieManager.setCookie(platform.writeUrl, trim + "=" + val + "; Domain=" + platform.domain + "; Path=/; Secure; SameSite=Lax; Max-Age=" + SessionManager.ONE_YEAR + (platform.httpOnly.contains(trim) ? "; HttpOnly" : ""));
                            }
                        }
                    }
                    cookieManager.flush();
                    WebStorage.getInstance().deleteAllData();
                    if (runnable != null) {
                        runnable.run();
                    }
                }
            }
        });
    }

    /** A cookie name or value may not hold separators, control characters or spaces. */
    static boolean safeToken(String str) {
        if (str == null || str.isEmpty() || str.length() > 4096) {
            return false;
        }
        for (int i = 0; i < str.length(); i++) {
            char c = str.charAt(i);
            if (c < 0x21 || c == 0x7f || c == ';' || c == ',' || c == '"' || c == '\\') {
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

    /**
     * Full sign-out: forgets which account owns the slot, drops every cookie, web storage and
     * cached page for the browser. Used when an account is removed or the browser is closed.
     */
    public static void wipe(Context context, String ownerKey, Runnable done) {
        if (ownerKey != null) {
            clearOwner(context, ownerKey);
        }
        generation++;
        final int gen = generation;
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.removeAllCookies(new ValueCallback<Boolean>() {
            @Override // android.webkit.ValueCallback
            public void onReceiveValue(Boolean ok) {
                if (gen != generation) {
                    return;
                }
                cookieManager.flush();
                WebStorage.getInstance().deleteAllData();
                if (done != null) {
                    done.run();
                }
            }
        });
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
        String capture = capture(platform);
        String value = value(str3, platform.userCookie);
        String value2 = value(str3, platform.tokenCookie);
        return value != null && value2 != null && value.equals(value(capture, platform.userCookie)) && value2.equals(value(capture, platform.tokenCookie));
    }
}
