package se.navet.popup;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import java.net.*;
import java.security.SecureRandom;
import java.util.*;

final class Prefs {
    static final int PORT = 7980;
    static final String VERSION = "1.0.1";

    static SharedPreferences get(Context c) { return c.getSharedPreferences("navet", Context.MODE_PRIVATE); }

    static synchronized String token(Context c) { return stored(c, "token", 8); }
    static synchronized String deviceId(Context c) { return stored(c, "id", 12); }

    private static String stored(Context c, String key, int len) {
        String v = get(c).getString(key, null);
        if (v == null) {
            String abc = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
            SecureRandom r = new SecureRandom();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < len; i++) b.append(abc.charAt(r.nextInt(abc.length())));
            v = b.toString();
            get(c).edit().putString(key, v).apply();
        }
        return v;
    }

    /** "auto", "en" or "sv" */
    static String language(Context c) { return get(c).getString("language", "auto"); }

    static Context localized(Context c, String lang) {
        if (lang == null || lang.isEmpty() || lang.equals("auto")) lang = language(c);
        if (lang.equals("auto")) return c;
        Configuration cfg = new Configuration(c.getResources().getConfiguration());
        cfg.setLocale(new Locale(lang));
        return c.createConfigurationContext(cfg);
    }

    static String ip() {
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses()))
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
            }
        } catch (Exception ignored) { }
        return "?";
    }
}
