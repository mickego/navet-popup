package se.navet.popup;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.*;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.view.*;
import org.json.*;
import java.io.OutputStream;
import java.net.*;
import java.net.URLDecoder;
import java.util.*;

/** Keeps the web server running, holds the queue and draws the popups. */
public class PopupService extends Service implements HttpServer.Handler {
    static final List<String> history = Collections.synchronizedList(new ArrayList<String>());

    private final Map<String, String> results = Collections.synchronizedMap(new LinkedHashMap<String, String>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 50; }
    });
    private NsdManager.RegistrationListener nsd;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Popup> queue = new ArrayList<Popup>();
    private final Map<String, Runnable> snoozed = new HashMap<String, Runnable>();
    private HttpServer server;
    private PopupView current;
    private Runnable timeout;
    private TextToSpeech tts;

    static void start(Context c) {
        Intent i = new Intent(c, PopupService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26)
                Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
            else c.startService(i);
        } catch (Exception ignored) { }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        foreground();
        server = new HttpServer(Prefs.PORT, Prefs.token(this), this);
        try { server.start(); } catch (Exception e) { history.add(0, "Server: " + e.getMessage()); }
        advertise();
    }

    /** Lets Home Assistant and the Tasker plugin find the TV by itself. */
    private void advertise() {
        NsdServiceInfo info = new NsdServiceInfo();
        info.setServiceName("Navet Popup " + Build.MODEL);
        info.setServiceType("_navetpopup._tcp.");
        info.setPort(Prefs.PORT);
        info.setAttribute("id", Prefs.deviceId(this));
        nsd = new NsdManager.RegistrationListener() {
            public void onServiceRegistered(NsdServiceInfo i) { }
            public void onRegistrationFailed(NsdServiceInfo i, int code) { }
            public void onServiceUnregistered(NsdServiceInfo i) { }
            public void onUnregistrationFailed(NsdServiceInfo i, int code) { }
        };
        try { ((NsdManager) getSystemService(NSD_SERVICE)).registerService(info, NsdManager.PROTOCOL_DNS_SD, nsd); }
        catch (Exception e) { history.add(0, "NSD: " + e.getMessage()); }
    }

    private void foreground() {
        Notification.Builder b = new Notification.Builder(this);
        if (Build.VERSION.SDK_INT >= 26) {
            try { // the channel API is newer than the SDK this is compiled with
                Class<?> ch = Class.forName("android.app.NotificationChannel");
                Object channel = ch.getConstructor(String.class, CharSequence.class, int.class)
                        .newInstance("navet", "Navet Popup", 2);
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                NotificationManager.class.getMethod("createNotificationChannel", ch).invoke(nm, channel);
                Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, "navet");
            } catch (Exception ignored) { }
        }
        b.setSmallIcon(R.drawable.icon).setContentTitle("Navet Popup").setContentText(getString(R.string.service));
        startForeground(1, b.build());
    }

    @Override public int onStartCommand(Intent i, int flags, int startId) {
        if (i != null && i.hasExtra("test")) show(new Popup(testPopup()));
        return START_STICKY;
    }

    @Override public void onDestroy() {
        server.stop();
        try { ((NsdManager) getSystemService(NSD_SERVICE)).unregisterService(nsd); } catch (Exception ignored) { }
        close();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    private JSONObject testPopup() {
        Context c = Prefs.localized(this, "auto");
        try {
            JSONArray b = new JSONArray()
                    .put(new JSONObject().put("id", "yes").put("label", c.getString(R.string.yes)).put("color", "#15803d"))
                    .put(new JSONObject().put("id", "no").put("label", c.getString(R.string.no)).put("color", "#b91c1c"))
                    .put(new JSONObject().put("id", "later").put("label", c.getString(R.string.later)).put("snooze", 1));
            return new JSONObject().put("title", c.getString(R.string.test_title))
                    .put("message", c.getString(R.string.test_message)).put("duration", 30).put("buttons", b);
        } catch (JSONException e) { return new JSONObject(); }
    }

    // ---- HTTP (runs on a server thread) ----
    @Override
    public String handle(String method, String path, String body) throws Exception {
        if (method.equals("GET") && path.equals("/info")) {
            return new JSONObject().put("device_id", Prefs.deviceId(this)).put("name", Build.MODEL)
                    .put("version", Prefs.VERSION).put("overlay", Settings.canDrawOverlays(this))
                    .put("dnd", Prefs.get(this).getBoolean("dnd", false)).toString();
        }
        if (method.equals("GET") && path.startsWith("/result?id=")) {
            String action = results.get(URLDecoder.decode(path.substring(11), "UTF-8"));
            JSONObject r = new JSONObject().put("done", action != null);
            if (action != null) r.put("action", action);
            return r.toString();
        }
        if (!method.equals("POST")) return null;
        final JSONObject o = body.isEmpty() ? new JSONObject() : new JSONObject(body);
        if (path.equals("/notify")) {
            if (!Settings.canDrawOverlays(this)) return "{\"ok\":false,\"error\":\"overlay_permission\"}";
            final Popup p = new Popup(o);
            if (p.title.isEmpty() && p.message.isEmpty() && p.buttons.isEmpty() && !o.has("image_url")
                    && !o.has("video_url") && !o.has("progress") && !o.has("tts")) {
                history.add(0, getString(R.string.empty) + " (" + body.length() + " B)");
                return "{\"ok\":false,\"error\":\"empty_popup\",\"received_bytes\":" + body.length() + "}";
            }
            if (Prefs.get(this).getBoolean("dnd", false) && !p.style.equals("alarm"))
                return "{\"ok\":false,\"error\":\"dnd\"}";
            results.remove(p.id);
            main.post(new Runnable() { public void run() { show(p); } });
            return new JSONObject().put("ok", true).put("id", p.id).toString();
        }
        if (path.equals("/dismiss")) {
            main.post(new Runnable() { public void run() { dismiss(o.optString("id")); } });
            return "{\"ok\":true}";
        }
        if (path.equals("/settings")) {
            if (o.has("dnd")) Prefs.get(this).edit().putBoolean("dnd", o.getBoolean("dnd")).apply();
            return "{\"ok\":true}";
        }
        return null;
    }

    // ---- queue and overlay (main thread only) ----
    private void show(Popup p) {
        cancelSnooze(p.id);
        for (Iterator<Popup> i = queue.iterator(); i.hasNext(); ) if (i.next().id.equals(p.id)) i.remove();
        if (current == null || current.popup.id.equals(p.id)) { close(); display(p, true); }
        else if (p.priority > current.popup.priority) { queue.add(0, current.popup); close(); display(p, true); }
        else if (queue.size() < 20) {
            int at = 0;
            while (at < queue.size() && queue.get(at).priority >= p.priority) at++;
            queue.add(at, p);
        }
    }

    private void dismiss(String id) {
        if (id.isEmpty()) {
            queue.clear();
            for (Runnable r : snoozed.values()) main.removeCallbacks(r);
            snoozed.clear();
        } else {
            cancelSnooze(id);
            for (Iterator<Popup> i = queue.iterator(); i.hasNext(); ) if (i.next().id.equals(id)) i.remove();
        }
        if (!id.isEmpty()) results.put(id, "dismissed");
        if (current != null && (id.isEmpty() || current.popup.id.equals(id))) {
            results.put(current.popup.id, "dismissed");
            close();
            next();
        }
    }

    private void cancelSnooze(String id) {
        Runnable r = snoozed.remove(id);
        if (r != null) main.removeCallbacks(r);
    }

    private void next() {
        if (current == null && !queue.isEmpty()) display(queue.remove(0), true);
    }

    private void display(final Popup p, boolean effects) {
        final PopupView v = new PopupView(this, p, new PopupView.Listener() {
            public void answer(Popup.Button b, String action) { finish(p, b, action); }
        });
        boolean interactive = !p.buttons.isEmpty();
        int flags = WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        // Without buttons the popup must not steal the remote from the TV.
        if (!interactive) flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        int type = Build.VERSION.SDK_INT >= 26 ? 2038 /* TYPE_APPLICATION_OVERLAY */ : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-2, -2, type, flags, PixelFormat.TRANSLUCENT);
        place(lp, p);
        try { ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(v, lp); }
        catch (Exception e) { history.add(0, "Overlay: " + e.getMessage()); v.release(); return; }
        current = v;
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(250).start();
        if (interactive) main.post(new Runnable() { public void run() { v.focusDefault(); } });
        if (p.duration > 0) {
            timeout = new Runnable() { public void run() { finish(p, null, "timeout"); } };
            main.postDelayed(timeout, p.duration * 1000L);
        }
        if (effects) effects(p);
    }

    private void place(WindowManager.LayoutParams lp, Popup p) {
        int margin = Math.round(getResources().getDisplayMetrics().widthPixels / 960f * p.json.optInt("margin", 20));
        String s = p.position;
        if (s.equals("custom")) { // x and y in percent of the screen, top left corner of the popup
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.x = getResources().getDisplayMetrics().widthPixels * p.json.optInt("x", 50) / 100;
            lp.y = getResources().getDisplayMetrics().heightPixels * p.json.optInt("y", 50) / 100;
            return;
        }
        int v = s.startsWith("top") ? Gravity.TOP : s.startsWith("bottom") ? Gravity.BOTTOM : Gravity.CENTER_VERTICAL;
        int h = s.endsWith("left") ? Gravity.LEFT : s.endsWith("right") ? Gravity.RIGHT : Gravity.CENTER_HORIZONTAL;
        lp.gravity = v | h;
        lp.x = h == Gravity.CENTER_HORIZONTAL ? 0 : margin;
        lp.y = v == Gravity.CENTER_VERTICAL ? 0 : margin;
    }

    private void effects(Popup p) {
        if (p.json.optBoolean("wake", p.style.equals("alarm"))) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "navet:popup").acquire(5000);
        }
        String sound = p.json.optString("sound", p.style.equals("alarm") ? "alarm" : "none");
        if (!sound.equals("none")) {
            try {
                final ToneGenerator t = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
                int tone = sound.equals("alarm") ? ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD : ToneGenerator.TONE_PROP_BEEP2;
                t.startTone(tone, sound.equals("alarm") ? 2000 : 300);
                main.postDelayed(new Runnable() { public void run() { t.release(); } }, 2500);
            } catch (RuntimeException ignored) { }
        }
        final String say = p.json.optString("tts");
        if (!say.isEmpty()) speak(say, p.language.equals("auto") ? Prefs.language(this) : p.language);
    }

    private boolean ttsReady;
    private void speak(final String text, final String lang) {
        final Runnable r = new Runnable() { public void run() {
            tts.setLanguage(lang.equals("auto") ? Locale.getDefault() : lang.equals("sv") ? new Locale("sv", "SE") : new Locale(lang));
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "navet");
        }};
        if (ttsReady) { r.run(); return; }
        if (tts != null) tts.shutdown();
        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) { ttsReady = true; main.post(r); }
            }
        });
    }

    private void finish(final Popup p, Popup.Button b, String action) {
        if (current == null || current.popup != p) return;
        // A timeout can select a default answer, for example "close the gate".
        String onTimeout = p.json.optString("timeout_action");
        if (action.equals("timeout") && !onTimeout.isEmpty()) action = onTimeout;
        close();
        history.add(0, android.text.format.DateFormat.format("HH:mm", new Date()) + "  " + p.title + " \u2192 " + (b != null ? b.label : action));
        while (history.size() > 20) history.remove(history.size() - 1);
        results.put(p.id, action);
        report(p, action);
        if (b != null && b.snooze > 0) {
            Runnable r = new Runnable() { public void run() { snoozed.remove(p.id); show(p); } };
            snoozed.put(p.id, r);
            main.postDelayed(r, b.snooze * 60000L);
        }
        next();
    }

    private void close() {
        if (timeout != null) main.removeCallbacks(timeout);
        timeout = null;
        if (current == null) return;
        current.release();
        try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(current); } catch (Exception ignored) { }
        current = null;
    }

    private void report(final Popup p, final String action) {
        if (p.callback.isEmpty()) return;
        new Thread() { public void run() {
            for (int attempt = 0; attempt < 3; attempt++) {
                try {
                    byte[] body = new JSONObject().put("id", p.id).put("action", action).put("token", Prefs.token(PopupService.this))
                            .toString().getBytes("UTF-8");
                    HttpURLConnection h = (HttpURLConnection) new URL(p.callback).openConnection();
                    h.setConnectTimeout(5000);
                    h.setReadTimeout(5000);
                    h.setDoOutput(true);
                    h.setRequestProperty("Content-Type", "application/json");
                    OutputStream o = h.getOutputStream();
                    o.write(body);
                    o.close();
                    if (h.getResponseCode() < 500) return;
                } catch (Exception ignored) { }
                try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
            }
        }}.start();
    }
}
