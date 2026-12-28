package se.navet.popup;

import org.json.*;
import java.util.*;

/** One popup as received from Home Assistant. */
final class Popup {
    static final class Button {
        String id, label, color; int snooze; boolean confirm;
    }
    final JSONObject json;
    final String id, title, message, position, size, style, language, callback;
    final int duration, priority;
    final List<Button> buttons = new ArrayList<Button>();

    Popup(JSONObject o) {
        json = o;
        id = o.optString("id", "").isEmpty() ? UUID.randomUUID().toString() : o.optString("id");
        title = o.optString("title", "");
        message = o.optString("message", "");
        position = o.optString("position", "top_right");
        size = o.optString("size", "medium");
        style = o.optString("style", "info");
        language = o.optString("language", "auto");
        callback = o.optString("callback_url", "");
        duration = Math.max(0, o.optInt("duration", 15));
        priority = o.optInt("priority", style.equals("alarm") ? 10 : 0);
        JSONArray a = o.optJSONArray("buttons");
        if (a == null) a = o.optJSONArray("actions"); // same shape as HA mobile notifications
        if (a != null) for (int i = 0; i < a.length() && buttons.size() < 6; i++) {
            Button b = new Button();
            JSONObject j = a.optJSONObject(i);
            if (j == null) { b.label = a.optString(i); b.id = b.label; }
            else {
                b.label = j.optString("label", j.optString("title", j.optString("id", j.optString("action"))));
                b.id = j.optString("id", j.optString("action", b.label));
                b.color = j.optString("color", "");
                b.snooze = j.optInt("snooze", 0);
                b.confirm = j.optBoolean("confirm", false);
            }
            buttons.add(b);
        }
    }
}
