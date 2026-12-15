package app.androidfarming;

import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class Account {
    String cookies;
    /** The last login that was known to work. Kept when the live cookies are lost, so the session can be brought back. */
    String goodCookies;
    long created;
    boolean desktop;
    String id;
    long lastUsed;
    String name;
    boolean named;
    /** A new page that is not saved yet. Hidden from lists, counts and backups until the user saves it. */
    boolean draft;
    /** Marked by the user for fixing later (shown in the Pages list, found by search). */
    boolean flagged;
    /**
     * Set when the login is broken and the user is fixing it: the account and its pages are kept,
     * they take no part in Follow runs, and account checks still look at them.
     */
    boolean repairing;
    /** When Facebook limited this account (0 = not marked). Saved with the account. */
    long limitedSince;
    /** Password the user chose to save for this login. Lives only inside the encrypted accounts file. */
    String password;
    /** Phone number and email the user uses to sign in to this login. Saved only inside the encrypted file. */
    String phone;
    String email;
    /** Login-code key (base32) for this account. Saved only inside the encrypted accounts file. */
    String totpSecret;
    String pageId;
    String parentId;
    String platform = "facebook";
    int slot;
    String userId;

    /* JADX INFO: Access modifiers changed from: package-private */
    public Account copy() {
        Account account = new Account();
        account.cookies = this.cookies;
        account.goodCookies = this.goodCookies;
        account.created = this.created;
        account.desktop = this.desktop;
        account.id = this.id;
        account.lastUsed = this.lastUsed;
        account.name = this.name;
        account.named = this.named;
        account.draft = this.draft;
        account.flagged = this.flagged;
        account.repairing = this.repairing;
        account.limitedSince = this.limitedSince;
        account.password = this.password;
        account.phone = this.phone;
        account.email = this.email;
        account.totpSecret = this.totpSecret;
        account.pageId = this.pageId;
        account.parentId = this.parentId;
        account.platform = this.platform;
        account.slot = this.slot;
        account.userId = this.userId;
        return account;
    }

    public Platform plat() {
        return Platform.get(this.platform);
    }

    public boolean isPage() {
        return this.pageId != null && this.pageId.length() > 0;
    }

    public boolean signedIn() {
        return plat().loggedIn(this.cookies);
    }

    public boolean isEmpty() {
        return this.userId == null && !signedIn();
    }

    public JSONObject toJson() throws JSONException {
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("id", this.id);
        jSONObject.put("name", this.name);
        jSONObject.put("created", this.created);
        jSONObject.put("lastUsed", this.lastUsed);
        jSONObject.put("userId", this.userId == null ? "" : this.userId);
        jSONObject.put("cookies", this.cookies == null ? "" : this.cookies);
        jSONObject.put("goodCookies", this.goodCookies == null ? "" : this.goodCookies);
        jSONObject.put("named", this.named);
        jSONObject.put("draft", this.draft);
        jSONObject.put("flagged", this.flagged);
        jSONObject.put("repairing", this.repairing);
        jSONObject.put("limitedSince", this.limitedSince);
        jSONObject.put("slot", this.slot);
        jSONObject.put("desktop", this.desktop);
        jSONObject.put("platform", this.platform);
        jSONObject.put("pageId", this.pageId == null ? "" : this.pageId);
        jSONObject.put("parentId", this.parentId != null ? this.parentId : "");
        jSONObject.put("password", this.password == null ? "" : this.password);
        jSONObject.put("phone", this.phone == null ? "" : this.phone);
        jSONObject.put("email", this.email == null ? "" : this.email);
        jSONObject.put("totpSecret", this.totpSecret == null ? "" : this.totpSecret);
        return jSONObject;
    }

    public static Account fromJson(JSONObject jSONObject) {
        Account account = new Account();
        account.id = jSONObject.optString("id");
        account.name = jSONObject.optString("name");
        account.created = jSONObject.optLong("created");
        account.lastUsed = jSONObject.optLong("lastUsed");
        String optString = jSONObject.optString("userId");
        if (optString.length() == 0) {
            optString = null;
        }
        account.userId = optString;
        String optString2 = jSONObject.optString("cookies");
        if (optString2.length() == 0) {
            optString2 = null;
        }
        account.cookies = optString2;
        String goodCookies = jSONObject.optString("goodCookies");
        account.goodCookies = goodCookies.length() == 0 ? null : goodCookies;
        account.named = jSONObject.optBoolean("named", true);
        account.draft = jSONObject.optBoolean("draft", false);
        account.flagged = jSONObject.optBoolean("flagged", false);
        account.repairing = jSONObject.optBoolean("repairing", false);
        account.limitedSince = jSONObject.optLong("limitedSince", 0L);
        account.slot = jSONObject.optInt("slot", 0);
        account.desktop = jSONObject.optBoolean("desktop", false);
        String optString3 = jSONObject.optString("platform");
        if (!Platform.known(optString3)) {
            optString3 = "facebook";
        }
        account.platform = optString3;
        String optString4 = jSONObject.optString("pageId");
        if (optString4.length() == 0) {
            optString4 = null;
        }
        account.pageId = optString4;
        String optString5 = jSONObject.optString("parentId");
        account.parentId = optString5.length() != 0 ? optString5 : null;
        String optPassword = jSONObject.optString("password");
        account.password = optPassword.length() != 0 ? optPassword : null;
        String optPhone = jSONObject.optString("phone");
        account.phone = optPhone.length() != 0 ? optPhone : null;
        String optEmail = jSONObject.optString("email");
        account.email = optEmail.length() != 0 ? optEmail : null;
        String optTotp = jSONObject.optString("totpSecret");
        account.totpSecret = optTotp.length() != 0 ? optTotp : null;
        return account;
    }
}
