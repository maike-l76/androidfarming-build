package app.androidfarming;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.util.Locale;

/* loaded from: classes.dex */
final class Links {
    private static final String[] APP_HOSTS = {"facebook.com", "fb.com", "fb.me", "fb.watch", "fbcdn.net", "fbsbx.com", "messenger.com", "facebook.net"};
    static final int MAX_LEN = 2000;

    private Links() {
    }

    static boolean isAppHost(String str) {
        if (str == null) {
            return false;
        }
        for (String str2 : APP_HOSTS) {
            if (str.equals(str2) || str.endsWith("." + str2)) {
                return true;
            }
        }
        return false;
    }

    public static String normalize(String str) {
        return normalize(str, 0);
    }

    private static String normalize(String str, int i) {
        String str2;
        String host;
        char charAt;
        if (str == null) {
            return null;
        }
        String trim = str.trim();
        if (trim.length() == 0 || trim.length() > MAX_LEN) {
            return null;
        }
        for (int i2 = 0; i2 < trim.length(); i2++) {
            char charAt2 = trim.charAt(i2);
            if (charAt2 <= ' ' || charAt2 == 127 || charAt2 == '\\' || charAt2 == '<' || charAt2 == '>' || charAt2 == '\"' || charAt2 == '\'') {
                return null;
            }
        }
        String lowerCase = trim.toLowerCase(Locale.US);
        if (lowerCase.startsWith("https://")) {
            str2 = "https://" + trim.substring(8);
        } else if (lowerCase.startsWith("http://")) {
            str2 = "https://" + trim.substring(7);
        } else {
            if (lowerCase.contains("://")) {
                return null;
            }
            int length = trim.length();
            int i3 = 0;
            while (true) {
                if (i3 >= trim.length()) {
                    i3 = length;
                    break;
                }
                char charAt3 = trim.charAt(i3);
                if (charAt3 == '/' || charAt3 == '?' || charAt3 == '#') {
                    break;
                }
                i3++;
            }
            if (trim.substring(0, i3).indexOf(58) >= 0) {
                return null;
            }
            str2 = "https://" + trim;
        }
        try {
            URI uri = new URI(str2);
            if (uri.getUserInfo() != null) {
                return null;
            }
            int port = uri.getPort();
            if ((port != -1 && port != 443) || (host = uri.getHost()) == null) {
                return null;
            }
            String lowerCase2 = host.toLowerCase(Locale.US);
            if (!isAppHost(lowerCase2)) {
                return null;
            }
            if (!lowerCase2.equals("l.facebook.com") && !lowerCase2.equals("lm.facebook.com")) {
                int i4 = 8;
                while (i4 < str2.length() && (charAt = str2.charAt(i4)) != '/' && charAt != '?' && charAt != '#') {
                    i4++;
                }
                return "https://" + lowerCase2 + str2.substring(i4);
            }
            String queryParam = queryParam(uri.getRawQuery(), "u");
            if (queryParam == null) {
                return null;
            }
            return normalize(queryParam, i + 1);
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private static String queryParam(String str, String str2) {
        if (str == null) {
            return null;
        }
        for (String str3 : str.split("&")) {
            int indexOf = str3.indexOf(61);
            if (indexOf > 0 && str3.substring(0, indexOf).equals(str2)) {
                try {
                    return URLDecoder.decode(str3.substring(indexOf + 1), "UTF-8");
                } catch (UnsupportedEncodingException e) {
                    return null;
                } catch (IllegalArgumentException e2) {
                    return null;
                }
            }
        }
        return null;
    }

    public static boolean isBlocked(String str) {
        if (str == null) {
            return true;
        }
        int indexOf = str.indexOf(47, 8);
        String substring = indexOf < 0 ? "/" : str.substring(indexOf);
        int indexOf2 = substring.indexOf(63);
        if (indexOf2 >= 0) {
            substring = substring.substring(0, indexOf2);
        }
        int indexOf3 = substring.indexOf(35);
        if (indexOf3 >= 0) {
            substring = substring.substring(0, indexOf3);
        }
        String replaceFirst = substring.toLowerCase(Locale.US).replaceFirst("^/v[0-9]+\\.[0-9]+(?=/)", "");
        return replaceFirst.startsWith("/logout") || replaceFirst.startsWith("/a/") || replaceFirst.startsWith("/ajax") || replaceFirst.startsWith("/api") || replaceFirst.startsWith("/dialog") || replaceFirst.startsWith("/login/") || replaceFirst.startsWith("/connect") || replaceFirst.startsWith("/plugins") || replaceFirst.startsWith("/oauth") || replaceFirst.startsWith("/settings/deactivate") || replaceFirst.startsWith("/help/delete");
    }

    public static String safe(String str) {
        String normalize = normalize(str);
        if (normalize == null || isBlocked(normalize)) {
            return null;
        }
        return normalize;
    }

    public static String forMode(String str, boolean z) {
        if (str == null) {
            return null;
        }
        // A desktop link typed as web.facebook.com or www.facebook.com is kept exactly as the user gave it.
        if (z && str.matches("^https://(?:web|www)\\.facebook\\.com(?=[/?#]|$).*")) {
            return str;
        }
        return str.replaceFirst("^https://(?:m\\.|www\\.|web\\.|touch\\.)?facebook\\.com(?=[/?#]|$)", "https://" + (z ? "www.facebook.com" : "m.facebook.com"));
    }

    public static String label(String str) {
        if (str == null) {
            return "";
        }
        if (str.startsWith("https://")) {
            str = str.substring(8);
        }
        if (str.startsWith("www.")) {
            str = str.substring(4);
        } else if (str.startsWith("m.")) {
            str = str.substring(2);
        }
        return str.endsWith("/") ? str.substring(0, str.length() - 1) : str;
    }
}
