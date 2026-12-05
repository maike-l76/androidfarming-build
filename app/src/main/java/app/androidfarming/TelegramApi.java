package app.androidfarming;

import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Minimal Telegram Bot API client over HTTPS. The token is only ever put in the request URL, never logged. */
final class TelegramApi {
    private static final String BASE = "https://api.telegram.org/bot";

    private TelegramApi() {
    }

    /** Long-polls for new updates. Blocks for up to timeoutSec seconds when nothing is waiting. */
    static JSONArray updates(String token, long offset, int timeoutSec) throws IOException, JSONException {
        JSONObject p = new JSONObject();
        p.put("offset", offset);
        p.put("timeout", timeoutSec);
        p.put("allowed_updates", new JSONArray().put("message").put("callback_query").put("chat_member"));
        return call(token, "getUpdates", p, timeoutSec * 1000 + 15000).getJSONArray("result");
    }

    static void send(String token, long chatId, String text, JSONObject markup) {
        try {
            sendChecked(token, chatId, text, markup);
        } catch (Exception e) {
            Log.w("TelegramApi", "sendMessage failed: " + e.getClass().getSimpleName());
        }
    }

    /** Sends a message and reports the error, so a broadcast can tell a blocked customer from a temporary failure. */
    static void sendChecked(String token, long chatId, String text, JSONObject markup) throws IOException, JSONException {
        JSONObject p = new JSONObject();
        p.put("chat_id", chatId);
        p.put("text", text);
        if (markup != null) {
            p.put("reply_markup", markup);
        }
        call(token, "sendMessage", p, 20000);
    }

    /**
     * Sends a message with Telegram HTML formatting (bold, monospace). Callers must escape dynamic text.
     * If Telegram rejects the markup, the same text is sent without the tags.
     */
    static void sendHtml(String token, long chatId, String text, JSONObject markup) {
        try {
            JSONObject p = new JSONObject();
            p.put("chat_id", chatId);
            p.put("text", text);
            p.put("parse_mode", "HTML");
            p.put("disable_web_page_preview", true);
            if (markup != null) {
                p.put("reply_markup", markup);
            }
            call(token, "sendMessage", p, 20000);
        } catch (Exception e) {
            String why = e.getMessage() == null ? "" : e.getMessage();
            if (!why.contains("Bad Request")) {
                Log.w("TelegramApi", "sendMessage failed: " + e.getClass().getSimpleName());
                return;
            }
            send(token, chatId, stripHtml(text), markup);
        }
    }

    /** Removes the HTML tags used here and restores the escaped characters. */
    static String stripHtml(String text) {
        return text.replaceAll("</?[a-z]+>", "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }

    /** Sends a message and returns its id so it can be edited later. Returns 0 when sending fails. */
    static long sendGetId(String token, long chatId, String text, JSONObject markup) {
        try {
            JSONObject p = new JSONObject();
            p.put("chat_id", chatId);
            p.put("text", text);
            p.put("parse_mode", "HTML");
            p.put("disable_web_page_preview", true);
            if (markup != null) {
                p.put("reply_markup", markup);
            }
            return call(token, "sendMessage", p, 20000).getJSONObject("result").getLong("message_id");
        } catch (Exception e) {
            Log.w("TelegramApi", "sendMessage failed: " + e.getClass().getSimpleName());
            return 0L;
        }
    }

    /** Replaces the text of an earlier message. Returns false when Telegram refuses, so the caller can send a new one. */
    static boolean edit(String token, long chatId, long messageId, String text, JSONObject markup) {
        try {
            JSONObject p = new JSONObject();
            p.put("chat_id", chatId);
            p.put("message_id", messageId);
            p.put("text", text);
            p.put("parse_mode", "HTML");
            p.put("disable_web_page_preview", true);
            if (markup != null) {
                p.put("reply_markup", markup);
            }
            call(token, "editMessageText", p, 20000);
            return true;
        } catch (Exception e) {
            Log.w("TelegramApi", "editMessageText failed: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** Removes a message the bot sent, so a finished step does not stay on the chat. Failures are ignored. */
    static void delete(String token, long chatId, long messageId) {
        try {
            JSONObject p = new JSONObject();
            p.put("chat_id", chatId);
            p.put("message_id", messageId);
            call(token, "deleteMessage", p, 20000);
        } catch (Exception e) {
            Log.w("TelegramApi", "deleteMessage failed: " + e.getClass().getSimpleName());
        }
    }

    /** Shows the bot's commands in the Menu button of every private chat. Returns false if Telegram refused. */
    static boolean setMenuCommands(String token) {
        try {
            JSONArray list = new JSONArray()
                    .put(new JSONObject().put("command", "start").put("description", "Start / শুরু করুন"))
                    .put(new JSONObject().put("command", "menu").put("description", "Packages / প্যাকেজ"))
                    .put(new JSONObject().put("command", "balance").put("description", "Balance / ব্যালেন্স"))
                    .put(new JSONObject().put("command", "orders").put("description", "Orders / অর্ডার"))
                    .put(new JSONObject().put("command", "stop").put("description", "Stop promotions / প্রচার বন্ধ"));
            call(token, "setMyCommands", new JSONObject().put("commands", list), 20000);
            call(token, "setChatMenuButton", new JSONObject().put("menu_button", new JSONObject().put("type", "commands")), 20000);
            return true;
        } catch (Exception e) {
            Log.w("TelegramApi", "setMyCommands failed");
            return false;
        }
    }

    /** True when the user is a member, admin or owner of the group. Throws when Telegram cannot check it. */
    static boolean isMember(String token, String group, long userId) throws IOException, JSONException {
        JSONObject r = call(token, "getChatMember", new JSONObject().put("chat_id", group).put("user_id", userId), 20000);
        String status = r.optJSONObject("result") == null ? "" : r.getJSONObject("result").optString("status");
        return "member".equals(status) || "administrator".equals(status) || "creator".equals(status);
    }

    static void answer(String token, String callbackId) {
        try {
            call(token, "answerCallbackQuery", new JSONObject().put("callback_query_id", callbackId), 20000);
        } catch (Exception e) {
            Log.w("TelegramApi", "answerCallbackQuery failed");
        }
    }

    /** Builds an inline keyboard. Each cell is "Label|callback_data", or "Label|copy:TEXT" for a copy button. */
    static JSONObject markup(String[]... rows) throws JSONException {
        JSONArray kb = new JSONArray();
        for (String[] row : rows) {
            JSONArray r = new JSONArray();
            for (String cell : row) {
                int bar = cell.lastIndexOf('|');
                String label = cell.substring(0, bar);
                String data = cell.substring(bar + 1);
                JSONObject b = new JSONObject().put("text", label);
                if (data.startsWith("url:")) {
                    // Opens a link, such as tg://user?id=... to start a chat with the admin.
                    b.put("url", data.substring(4));
                } else if (data.startsWith("copy:")) {
                    // One tap copies the text to the customer's clipboard (Bot API 7.11+ clients).
                    b.put("copy_text", new JSONObject().put("text", data.substring(5)));
                } else {
                    b.put("callback_data", data);
                }
                r.put(b);
            }
            kb.put(r);
        }
        return new JSONObject().put("inline_keyboard", kb);
    }

    /** A persistent bottom menu. Each row is a list of button labels; tapping one sends its label as a message. */
    static JSONObject replyMenu(String[]... rows) throws JSONException {
        JSONArray kb = new JSONArray();
        for (String[] row : rows) {
            JSONArray r = new JSONArray();
            for (String label : row) {
                r.put(new JSONObject().put("text", label));
            }
            kb.put(r);
        }
        return new JSONObject().put("keyboard", kb).put("resize_keyboard", true).put("is_persistent", true);
    }

    static void sendWithMenu(String token, long chatId, String text, JSONObject menu) {
        sendHtml(token, chatId, text, menu);
    }

    private static JSONObject call(String token, String method, JSONObject params, int readTimeoutMs) throws IOException, JSONException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(BASE + token + "/" + method).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(readTimeoutMs);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            OutputStream out = conn.getOutputStream();
            try {
                out.write(params.toString().getBytes("UTF-8"));
            } finally {
                out.close();
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String text = in == null ? "" : read(in);
            JSONObject o = new JSONObject(text);
            if (!o.optBoolean("ok", false)) {
                throw new IOException("telegram " + method + ": " + o.optString("description", "error " + code));
            }
            return o;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = in.read(chunk)) != -1) {
                buf.write(chunk, 0, n);
            }
            return buf.toString("UTF-8");
        } finally {
            in.close();
        }
    }
}
