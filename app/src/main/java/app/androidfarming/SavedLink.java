package app.androidfarming;

import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class SavedLink {
    long created;
    String id;
    String title;
    String url;
    /** The Work Place this link belongs to. Never null after loading. */
    String workPlace = WorkPlaceStore.DEFAULT_ID;
    /** Customer WhatsApp number (digits with country code), or null when not given. */
    String phone;
    /** Order id such as AF-0001, created when a number is added. Null when there is no number. */
    String orderId;

    public String display() {
        return (this.title == null || this.title.length() <= 0) ? Links.label(this.url) : this.title;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("id", this.id);
        jSONObject.put("title", this.title == null ? "" : this.title);
        jSONObject.put("url", this.url);
        jSONObject.put("created", this.created);
        jSONObject.put("workPlace", this.workPlace == null ? WorkPlaceStore.DEFAULT_ID : this.workPlace);
        jSONObject.put("phone", this.phone == null ? "" : this.phone);
        jSONObject.put("orderId", this.orderId == null ? "" : this.orderId);
        return jSONObject;
    }

    public static SavedLink fromJson(JSONObject jSONObject) {
        SavedLink savedLink = new SavedLink();
        savedLink.id = jSONObject.optString("id");
        String optString = jSONObject.optString("title");
        if (optString.length() == 0) {
            optString = null;
        }
        savedLink.title = optString;
        savedLink.url = jSONObject.optString("url");
        savedLink.created = jSONObject.optLong("created");
        String place = jSONObject.optString("workPlace");
        savedLink.workPlace = place.length() == 0 ? WorkPlaceStore.DEFAULT_ID : place;
        String phone = jSONObject.optString("phone");
        savedLink.phone = phone.length() == 0 ? null : phone;
        String order = jSONObject.optString("orderId");
        savedLink.orderId = order.length() == 0 ? null : order;
        return savedLink;
    }
}
