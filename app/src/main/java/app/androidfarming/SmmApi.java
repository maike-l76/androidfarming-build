package app.androidfarming;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Talks to an SMM panel over the standard v2 API: a form POST with "key" and "action". Runs on a background thread only. */
final class SmmApi {
    static final int NETWORK = 1;
    static final int PANEL = 2;

    static final class ApiException extends Exception {
        final int kind;
        /** True when the request may already have reached the panel, so the order might exist there. */
        final boolean uncertain;

        ApiException(int kind, String message, boolean uncertain) {
            super(message);
            this.kind = kind;
            this.uncertain = uncertain;
        }
    }

    private SmmApi() {
    }

    static String balance(String apiUrl, String key) throws ApiException {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("action", "balance");
        JSONObject o = asObject(request(apiUrl, key, p, false));
        return o.optString("balance") + " " + o.optString("currency");
    }

    static JSONArray services(String apiUrl, String key) throws ApiException {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("action", "services");
        Object r = request(apiUrl, key, p, false);
        if (r instanceof JSONArray) {
            return (JSONArray) r;
        }
        throw new ApiException(PANEL, "unexpected response", false);
    }

    /** Places one order and returns the panel's order id. */
    static String order(String apiUrl, String key, String serviceId, String link, int qty) throws ApiException {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("action", "add");
        p.put("service", serviceId);
        p.put("link", link);
        p.put("quantity", String.valueOf(qty));
        JSONObject o = asObject(request(apiUrl, key, p, true));
        String id = o.optString("order", "");
        if (id.isEmpty()) {
            throw new ApiException(PANEL, o.optString("error", "no order id"), false);
        }
        return id;
    }

    /** Asks the panel to refill a finished order. Returns the refill id. */
    static String refill(String apiUrl, String key, String orderId) throws ApiException {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("action", "refill");
        p.put("order", orderId);
        JSONObject o = asObject(request(apiUrl, key, p, false));
        String id = o.optString("refill", "");
        if (id.isEmpty()) {
            throw new ApiException(PANEL, o.optString("error", "refill not accepted"), false);
        }
        return id;
    }

    /** Asks the panel to cancel an order. Returns true when the panel accepted it. */
    static boolean cancel(String apiUrl, String key, String orderId) throws ApiException {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("action", "cancel");
        p.put("orders", orderId);
        Object r = request(apiUrl, key, p, false);
        if (r instanceof JSONArray) {
            JSONArray arr = (JSONArray) r;
            JSONObject o = arr.length() > 0 ? arr.optJSONObject(0) : null;
            if (o == null) {
                return false;
            }
            if (o.has("error")) {
                throw new ApiException(PANEL, o.optString("error"), false);
            }
            if (o.optJSONObject("cancel") != null) {
                throw new ApiException(PANEL, o.optJSONObject("cancel").optString("error", "cancel not accepted"), false);
            }
            return o.has("cancel");
        }
        JSONObject o = asObject(r);
        throw new ApiException(PANEL, o.optString("error", "cancel not accepted"), false);
    }

    /** Checks a refill started with refill(). Returns the panel's state text, such as "Completed". */
    static String refillStatus(String apiUrl, String key, String refillId) throws ApiException {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("action", "refill_status");
        p.put("refill", refillId);
        JSONObject o = asObject(request(apiUrl, key, p, false));
        if (o.has("error")) {
            throw new ApiException(PANEL, o.optString("error"), false);
        }
        return o.optString("status", "");
    }

    static JSONObject status(String apiUrl, String key, String orderId) throws ApiException {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("action", "status");
        p.put("order", orderId);
        return asObject(request(apiUrl, key, p, false));
    }

    private static JSONObject asObject(Object r) throws ApiException {
        if (r instanceof JSONObject) {
            return (JSONObject) r;
        }
        throw new ApiException(PANEL, "unexpected response", false);
    }

    private static Object request(String apiUrl, String key, Map<String, String> params, boolean isOrder) throws ApiException {
        StringBuilder body = new StringBuilder("key=").append(enc(key));
        for (Map.Entry<String, String> e : params.entrySet()) {
            body.append('&').append(enc(e.getKey())).append('=').append(enc(e.getValue()));
        }
        String text;
        boolean sent = false;
        HttpURLConnection conn = null;
        try {
            URL url = new URL(apiUrl);
            if (!"https".equalsIgnoreCase(url.getProtocol())) {
                throw new ApiException(PANEL, "https link required", false);
            }
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(40000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(data);
            }
            sent = true;
            int code = conn.getResponseCode();
            text = read(code >= 400 ? conn.getErrorStream() : conn.getInputStream());
        } catch (IOException e) {
            throw new ApiException(NETWORK, "network", sent && isOrder);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        String trimmed = text == null ? "" : text.trim();
        try {
            if (trimmed.startsWith("[")) {
                return new JSONArray(trimmed);
            }
            if (trimmed.startsWith("{")) {
                JSONObject o = new JSONObject(trimmed);
                if (o.has("error")) {
                    throw new ApiException(PANEL, o.optString("error"), false);
                }
                return o;
            }
        } catch (JSONException e) {
            throw new ApiException(PANEL, "bad response", isOrder);
        }
        throw new ApiException(PANEL, "bad response", isOrder);
    }

    private static String read(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        try (InputStream src = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = src.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }
}
