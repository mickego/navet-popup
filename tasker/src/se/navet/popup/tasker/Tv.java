package se.navet.popup.tasker;

import org.json.*;
import java.io.*;
import java.net.*;

/** Builds the popup from the saved settings and talks to the TV. */
final class Tv {
    static final String[] KEYS = {"host", "code", "title", "message", "icon", "position", "size", "style", "sound",
            "duration", "tts", "progress", "c1", "c2", "c3", "c4", "k1", "k2", "k3", "k4",
            "default_choice", "timeout_choice", "wait",
            "color", "text_color", "background", "opacity", "bg_image", "bg_file", "image_dim", "col1", "col2", "col3", "col4"};

    interface Values { String get(String key); }

    static JSONObject popup(Values v) throws JSONException {
        JSONObject p = new JSONObject();
        for (String k : new String[]{"title", "message", "icon", "position", "size", "style", "sound", "tts"})
            if (!v.get(k).isEmpty()) p.put(k, v.get(k));
        if (v.get("sound").equals("none")) p.remove("sound"); // alarms keep their own sound
        for (String k : new String[]{"color", "text_color", "background"})
            if (!v.get(k).isEmpty()) p.put(k, v.get(k).trim());
        for (String k : new String[]{"opacity", "image_dim"})
            if (!v.get(k).isEmpty()) p.put(k, number(v.get(k), k.equals("opacity") ? 92 : 45));
        // A picture chosen on the phone travels inside the popup; otherwise an address.
        String picture = v.get("bg_data").isEmpty() ? v.get("bg_image") : v.get("bg_data");
        if (!picture.isEmpty()) p.put("background_image", picture);
        int duration = number(v.get("duration"), 15);
        p.put("duration", duration);
        if (!v.get("progress").isEmpty()) p.put("progress", number(v.get("progress"), 0));
        JSONArray buttons = new JSONArray();
        for (int i = 1; i <= 4; i++) {
            if (v.get("c" + i).isEmpty()) continue;
            buttons.put(new JSONObject().put("id", "choice" + i).put("label", v.get("c" + i))
                    .put("confirm", v.get("k" + i).equals("true"))
                    .put("color", v.get("col" + i).trim()));
        }
        // A popup that stays, or one we wait for without choices, needs a way to close it.
        if (buttons.length() == 0 && (duration == 0 || v.get("wait").equals("true")))
            buttons.put(new JSONObject().put("id", "ok").put("label", "OK"));
        if (buttons.length() > 0) p.put("buttons", buttons);
        if (number(v.get("default_choice"), 0) > 0) p.put("default_button", "choice" + number(v.get("default_choice"), 0));
        if (number(v.get("timeout_choice"), 0) > 0) p.put("timeout_action", "choice" + number(v.get("timeout_choice"), 0));
        return p;
    }

    static int number(String s, int fallback) {
        try { return Math.max(0, Integer.parseInt(s.trim())); }
        catch (NumberFormatException e) { return fallback; }
    }

    static JSONObject request(String host, String code, String path, JSONObject body) throws IOException, JSONException {
        host = host.trim();
        if (host.indexOf(':') < 0) host += ":7980";
        HttpURLConnection h = (HttpURLConnection) new URL("http://" + host + path).openConnection();
        h.setConnectTimeout(5000);
        h.setReadTimeout(8000);
        h.setRequestProperty("X-Navet-Token", code.trim().toUpperCase(java.util.Locale.ROOT));
        if (body != null) {
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            OutputStream o = h.getOutputStream();
            o.write(body.toString().getBytes("UTF-8"));
            o.close();
        }
        int status = h.getResponseCode();
        if (status == 401) throw new IOException("unauthorized");
        if (status == 404) throw new IOException("404: update Navet Popup on the TV");
        if (status != 200) throw new IOException("HTTP " + status);
        InputStream in = h.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return new JSONObject(out.toString("UTF-8"));
    }

    /** Shows the popup; with wait it returns the answer, otherwise null. */
    static String run(Values v, boolean wait) throws Exception {
        JSONObject popup = popup(v);
        JSONObject sent = request(v.get("host"), v.get("code"), "/notify", popup);
        if (!sent.optBoolean("ok")) throw new IOException(sent.optString("error"));
        if (!wait) return null;
        String path = "/result?id=" + URLEncoder.encode(sent.getString("id"), "UTF-8");
        long end = System.currentTimeMillis() + waitMillis(popup.getInt("duration"));
        int errors = 0;
        while (System.currentTimeMillis() < end) {
            Thread.sleep(1000);
            try {
                JSONObject r = request(v.get("host"), v.get("code"), path, null);
                if (r.optBoolean("done")) return r.getString("action");
                errors = 0;
            } catch (IOException e) {
                if (++errors >= 10) throw e;
            }
        }
        return "no_answer";
    }

    static int waitMillis(int duration) {
        return ((duration > 0 ? Math.min(duration, 3500) : 600) + 10) * 1000;
    }
}
