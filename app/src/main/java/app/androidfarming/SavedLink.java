package app.androidfarming;

import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class SavedLink {
    public long created;
    public String id;
    public String title;
    public String url;
    /** The Work Place this link belongs to. Never null after loading. */
    public String workPlace = WorkPlaceStore.DEFAULT_ID;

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
        return savedLink;
    }
}
