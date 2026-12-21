package app.androidfarming;

import android.webkit.CookieManager;
import android.webkit.WebView;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

/**
 * One WebView profile per account. Each profile has its own cookies, so accounts open side by side
 * in the same process without sharing a login. Assign the profile before the WebView loads anything.
 */
final class ProfileWebs {
    private static final String PREFIX = "acc-";

    private ProfileWebs() {
    }

    /** True when this phone's WebView supports separate profiles. */
    static boolean supported() {
        return WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE);
    }

    /** Creates (or reuses) the profile of an account and assigns it to the WebView. */
    static void attach(WebView web, String accountId) {
        Profile profile = ProfileStore.getInstance().getOrCreateProfile(PREFIX + accountId);
        WebViewCompat.setProfile(web, profile.getName());
    }

    /** The cookie store of an account's profile. */
    static CookieManager cookies(String accountId) {
        return ProfileStore.getInstance().getOrCreateProfile(PREFIX + accountId).getCookieManager();
    }

    /** The cookie jar an account's pages use: its own profile when the phone supports it, else the shared store. */
    static CookieManager jarFor(String accountId) {
        if (accountId != null && supported()) {
            return cookies(accountId);
        }
        return CookieManager.getInstance();
    }

    /** Removes an account's profile and its cookies. */
    static void delete(String accountId) {
        ProfileStore.getInstance().deleteProfile(PREFIX + accountId);
    }
}
