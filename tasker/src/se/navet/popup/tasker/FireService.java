package se.navet.popup.tasker;

import android.app.*;
import android.content.*;
import android.os.*;

/** Sends the popup and waits for the answer, then hands it to Tasker as variables. */
public class FireService extends Service {
    private final Handler main = new Handler(Looper.getMainLooper());
    private int running;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        Notification.Builder b = new Notification.Builder(this);
        if (Build.VERSION.SDK_INT >= 26) {
            try { // the channel API is newer than the SDK this is compiled with
                Class<?> ch = Class.forName("android.app.NotificationChannel");
                Object channel = ch.getConstructor(String.class, CharSequence.class, int.class)
                        .newInstance("navet", "Navet Popup", 2);
                NotificationManager.class.getMethod("createNotificationChannel", ch)
                        .invoke(getSystemService(NOTIFICATION_SERVICE), channel);
                Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, "navet");
            } catch (Exception ignored) { }
        }
        b.setSmallIcon(R.drawable.icon).setContentTitle(getString(R.string.app_name))
                .setContentText(getString(R.string.sending));
        startForeground(1, b.build());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, final int startId) {
        final Intent fire = intent == null ? null : (Intent) intent.getParcelableExtra("fire");
        if (fire == null) { if (running == 0) stopSelf(); return START_NOT_STICKY; }
        final Bundle settings = fire.getBundleExtra(FireReceiver.BUNDLE);
        running++;
        new Thread() { public void run() {
            Bundle vars = new Bundle();
            int code = Activity.RESULT_OK;
            try {
                final String picture = Picture.dataUri(FireService.this, settings.getString("bg_file", ""));
                Tv.Values v = new Tv.Values() { public String get(String k) {
                    return k.equals("bg_data") ? picture : settings.getString(k, "");
                } };
                String answer = Tv.run(v, v.get("wait").equals("true"));
                if (answer != null) {
                    vars.putString("%np_answer", answer);
                    String label = answer.startsWith("choice") ? v.get("c" + answer.substring(6)) : "";
                    vars.putString("%np_label", label);
                }
            } catch (Exception e) {
                code = Activity.RESULT_FIRST_USER + 1;
                vars.putString("%errmsg", String.valueOf(e.getMessage()));
            }
            finishTasker(fire, code, vars);
            main.post(new Runnable() { public void run() { if (--running == 0) stopSelf(); } });
        }}.start();
        return START_NOT_STICKY;
    }

    /** The reply protocol of Tasker's plugin library (signalFinish). */
    private void finishTasker(Intent fire, int resultCode, Bundle vars) {
        String uri = fire.getStringExtra(FireReceiver.COMPLETION);
        if (uri == null) return;
        try {
            Intent done = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME);
            done.putExtra("net.dinglisch.android.tasker.extras.RESULT_CODE", resultCode);
            done.putExtra("net.dinglisch.android.tasker.extras.VARIABLES", vars);
            String pkg = done.getStringExtra("net.dinglisch.android.tasker.EXTRA_CALL_SERVICE_PACKAGE");
            String cls = done.getStringExtra("net.dinglisch.android.tasker.EXTRA_CALL_SERVICE");
            if (pkg != null && cls != null) {
                done.setComponent(new ComponentName(pkg, cls));
                if (Build.VERSION.SDK_INT >= 26 && done.getBooleanExtra("net.dinglisch.android.tasker.EXTRA_CALL_SERVICE_FOREGROUND", false))
                    Context.class.getMethod("startForegroundService", Intent.class).invoke(this, done);
                else startService(done);
            } else sendBroadcast(done);
        } catch (Exception ignored) { }
    }
}
