package app.androidfarming;

import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class Account {
    String cookies;
    long created;
    boolean desktop;
    String id;
    long lastUsed;
    String name;
    boolean named;
    /** Password the user chose to save for this login. Lives only inside the encrypted accounts file. */
    String password;
    String pageId;
    String parentId;
    String platform = "facebook";
    int slot;
    String userId;

    /* JADX INFO: Access modifiers changed from: package-private */
    public Account copy() {
        Account account = new Account();
        account.cookies = this.cookies;
        account.created = this.created;
        account.desktop = this.desktop;
        account.id = this.id;
        account.lastUsed = this.lastUsed;
        account.name = this.name;
        account.named = this.named;
        account.password = this.password;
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
        jSONObject.put("named", this.named);
        jSONObject.put("slot", this.slot);
        jSONObject.put("desktop", this.desktop);
        jSONObject.put("platform", this.platform);
        jSONObject.put("pageId", this.pageId == null ? "" : this.pageId);
        jSONObject.put("parentId", this.parentId != null ? this.parentId : "");
        jSONObject.put("password", this.password == null ? "" : this.password);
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
        account.named = jSONObject.optBoolean("named", true);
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
        return account;
    }
}
