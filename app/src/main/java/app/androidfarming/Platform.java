package app.androidfarming;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/* loaded from: classes.dex */
public final class Platform {
    public final int color;
    public final String domain;
    public final String homeDesktop;
    public final String homeMobile;
    public final String[] hosts;
    public final Set<String> httpOnly;
    public final String id;
    public final String[] loginCookies;
    public final String name;
    public final String[] readUrls;
    public final String tokenCookie;
    public final String userCookie;
    public final String writeUrl;
    public static final Platform FACEBOOK = new Platform("facebook", "Facebook", -15173646, "https://m.facebook.com/", "https://www.facebook.com/", new String[]{"facebook.com", "fb.com", "fb.me", "fb.watch", "fbcdn.net", "fbsbx.com", "messenger.com", "facebook.net"}, new String[]{"https://m.facebook.com", "https://www.facebook.com", "https://facebook.com"}, "https://facebook.com", ".facebook.com", new String[]{"c_user"}, "c_user", "xs", new String[]{"xs", "datr", "sb", "fr", "ps_l", "ps_n"});
    public static final Platform INSTAGRAM = new Platform("instagram", "Instagram", -2019220, "https://www.instagram.com/", "https://www.instagram.com/", new String[]{"instagram.com", "cdninstagram.com", "fbcdn.net", "facebook.com", "facebook.net"}, new String[]{"https://www.instagram.com", "https://instagram.com"}, "https://instagram.com", ".instagram.com", new String[]{"sessionid"}, "ds_user_id", "sessionid", new String[]{"sessionid"});
    public static final Platform TIKTOK = new Platform("tiktok", "TikTok", -119723, "https://www.tiktok.com/", "https://www.tiktok.com/", new String[]{"tiktok.com", "tiktokv.com", "tiktokcdn.com", "tiktokcdn-us.com"}, new String[]{"https://www.tiktok.com", "https://tiktok.com"}, "https://tiktok.com", ".tiktok.com", new String[]{"sessionid", "sid_tt"}, "uid_tt", "sessionid", new String[]{"sessionid", "sid_tt", "sessionid_ss"});
    public static final Platform X = new Platform("x", "X", -14836752, "https://x.com/", "https://x.com/", new String[]{"x.com", "twitter.com", "twimg.com"}, new String[]{"https://x.com", "https://twitter.com"}, "https://x.com", ".x.com", new String[]{"auth_token"}, "twid", "auth_token", new String[]{"auth_token"});
    public static final Platform PINTEREST = new Platform("pinterest", "Pinterest", -1703901, "https://www.pinterest.com/", "https://www.pinterest.com/", new String[]{"pinterest.com", "pinimg.com"}, new String[]{"https://www.pinterest.com", "https://pinterest.com"}, "https://pinterest.com", ".pinterest.com", new String[]{"_pinterest_sess"}, "_pinterest_sess", "_pinterest_sess", new String[]{"_pinterest_sess"});
    public static final Platform REDDIT = new Platform("reddit", "Reddit", -47872, "https://www.reddit.com/", "https://www.reddit.com/", new String[]{"reddit.com", "redd.it", "redditstatic.com", "redditmedia.com"}, new String[]{"https://www.reddit.com", "https://reddit.com"}, "https://reddit.com", ".reddit.com", new String[]{"reddit_session", "token_v2"}, "reddit_session", "reddit_session", new String[]{"reddit_session"});
    public static final Platform LINKEDIN = new Platform("linkedin", "LinkedIn", -16095550, "https://www.linkedin.com/", "https://www.linkedin.com/", new String[]{"linkedin.com", "licdn.com"}, new String[]{"https://www.linkedin.com", "https://linkedin.com"}, "https://linkedin.com", ".linkedin.com", new String[]{"li_at"}, "li_at", "li_at", new String[]{"li_at"});
    private static final List<Platform> ALL = new ArrayList(Arrays.asList(FACEBOOK, INSTAGRAM, TIKTOK, X, PINTEREST, REDDIT, LINKEDIN));

    private Platform(String str, String str2, int i, String str3, String str4, String[] strArr, String[] strArr2, String str5, String str6, String[] strArr3, String str7, String str8, String[] strArr4) {
        this.id = str;
        this.name = str2;
        this.color = i;
        this.homeMobile = str3;
        this.homeDesktop = str4;
        this.hosts = strArr;
        this.readUrls = strArr2;
        this.writeUrl = str5;
        this.domain = str6;
        this.loginCookies = strArr3;
        this.userCookie = str7;
        this.tokenCookie = str8;
        this.httpOnly = new HashSet(Arrays.asList(strArr4));
    }

    public static List<Platform> all() {
        return ALL;
    }

    public static Platform get(String str) {
        if (str != null) {
            for (Platform platform : ALL) {
                if (platform.id.equals(str)) {
                    return platform;
                }
            }
        }
        return FACEBOOK;
    }

    public static boolean known(String str) {
        if (str == null) {
            return false;
        }
        Iterator<Platform> it = ALL.iterator();
        while (it.hasNext()) {
            if (it.next().id.equals(str)) {
                return true;
            }
        }
        return false;
    }

    public boolean loggedIn(String str) {
        if (str == null) {
            return false;
        }
        for (String str2 : this.loginCookies) {
            String value = SessionManager.value(str, str2);
            if (value != null && value.length() > 0) {
                return true;
            }
        }
        return false;
    }

    public boolean isAppHost(String str) {
        if (str == null) {
            return false;
        }
        String lowerCase = str.toLowerCase(Locale.US);
        for (String str2 : this.hosts) {
            if (lowerCase.equals(str2) || lowerCase.endsWith("." + str2)) {
                return true;
            }
        }
        return false;
    }

    public String initial() {
        return this.name.substring(0, 1);
    }
}
