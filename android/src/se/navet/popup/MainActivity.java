package se.navet.popup;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.*;

public class MainActivity extends Activity {
    @Override
    protected void onResume() {
        super.onResume();
        PopupService.start(this);
        draw();
    }

    private TextView add(LinearLayout l, String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setPadding(0, 8, 0, 8);
        l.addView(t);
        return t;
    }

    private Button button(LinearLayout l, String s, final Runnable r) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        l.addView(b, new LinearLayout.LayoutParams(-2, -2));
        return b;
    }

    private void draw() {
        final Context c = Prefs.localized(this, "auto");
        final boolean allowed = Settings.canDrawOverlays(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(64, 32, 64, 32);
        add(l, "Navet Popup " + Prefs.VERSION, 26);
        add(l, c.getString(R.string.address) + ": " + Prefs.ip() + ":" + Prefs.PORT, 20);
        add(l, c.getString(R.string.code) + ": " + Prefs.token(this), 20);
        add(l, c.getString(allowed ? R.string.perm_ok : R.string.perm_missing), 16);
        if (!allowed) {
            button(l, c.getString(R.string.perm_button), new Runnable() { public void run() {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                } catch (Exception e) { /* many Google TV devices lack the page, see the ADB text */ }
            }});
            add(l, c.getString(R.string.perm_adb), 14);
        }
        button(l, c.getString(R.string.test), new Runnable() { public void run() {
            startService(new Intent(MainActivity.this, PopupService.class).putExtra("test", true));
        }}).requestFocus();
        button(l, c.getString(R.string.help), new Runnable() { public void run() {
            startActivity(new Intent(MainActivity.this, HelpActivity.class));
        }});
        final String lang = Prefs.language(this);
        button(l, c.getString(R.string.language) + ": " + (lang.equals("sv") ? "Svenska" : lang.equals("en") ? "English" : "Auto"), new Runnable() { public void run() {
            String next = lang.equals("auto") ? "sv" : lang.equals("sv") ? "en" : "auto";
            Prefs.get(MainActivity.this).edit().putString("language", next).apply();
            draw();
        }});
        final boolean dnd = Prefs.get(this).getBoolean("dnd", false);
        button(l, c.getString(R.string.dnd) + ": " + c.getString(dnd ? R.string.on : R.string.off), new Runnable() { public void run() {
            Prefs.get(MainActivity.this).edit().putBoolean("dnd", !dnd).apply();
            draw();
        }});
        add(l, c.getString(R.string.history), 18);
        synchronized (PopupService.history) {
            for (String s : PopupService.history) add(l, s, 14);
        }
        ScrollView s = new ScrollView(this);
        s.addView(l);
        setContentView(s);
    }
}
