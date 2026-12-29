package se.navet.popup;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.*;
import android.view.animation.LinearInterpolator;
import android.widget.*;
import org.json.JSONObject;

/** The visible card. Built in code so that every popup can look different. */
class PopupView extends FrameLayout {
    interface Listener { void answer(Popup.Button button, String action); }

    final Popup popup;
    private final Listener listener;
    private final float unit;
    private MediaBox media;
    private View first, preferred;

    PopupView(Context c, Popup p, Listener l) {
        super(c);
        popup = p; listener = l;
        int screenW = c.getResources().getDisplayMetrics().widthPixels;
        int screenH = c.getResources().getDisplayMetrics().heightPixels;
        unit = screenW / 960f; // the layout is designed for a 960 wide TV screen
        build(c, screenW, screenH);
    }

    private int px(float v) { return Math.round(v * unit); }

    private static int color(String s, int fallback) {
        try { return s == null || s.isEmpty() ? fallback : Color.parseColor(s); }
        catch (IllegalArgumentException e) { return fallback; }
    }

    private int accent() {
        String s = popup.style;
        int c = s.equals("success") ? 0xff22c55e : s.equals("warning") ? 0xfff59e0b : s.equals("alarm") ? 0xffef4444 : 0xff38bdf8;
        return color(popup.json.optString("color"), c);
    }

    private GradientDrawable shape(int fill, int stroke, int strokeWidth, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(px(radius));
        if (strokeWidth > 0) d.setStroke(px(strokeWidth), stroke);
        return d;
    }

    private TextView text(Context c, String s, float size, int col) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(col);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px(size));
        return t;
    }

    private void build(Context c, int screenW, int screenH) {
        JSONObject j = popup.json;
        boolean full = popup.size.equals("fullscreen");
        boolean banner = popup.size.equals("banner");
        int width = full ? screenW - px(40) : banner ? screenW - px(40)
                : px(popup.size.equals("small") ? 260 : popup.size.equals("large") ? 520 : 360);
        if (j.optInt("width_percent") > 0) width = screenW * Math.min(100, Math.max(15, j.optInt("width_percent"))) / 100;

        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        int alpha = Math.round(255 * Math.min(100, Math.max(20, j.optInt("opacity", 92))) / 100f);
        int bg = (color(j.optString("background"), 0xff111827) & 0x00ffffff) | (alpha << 24);
        card.setBackground(shape(bg, accent(), popup.style.equals("alarm") ? 5 : 2, 14));
        card.setPadding(px(14), px(12), px(14), px(12));
        addView(card, new LayoutParams(width, full ? screenH - px(40) : -2));
        final String picture = j.optString("background_image");
        if (!picture.isEmpty()) backdrop(card, picture, alpha, bg, popup.style.equals("alarm") ? 5 : 2);

        String icon = j.optString("icon");
        String title = (icon.isEmpty() ? "" : icon + "  ") + popup.title;
        if (!title.isEmpty()) {
            TextView t = text(c, title, 20, accent());
            t.setTypeface(null, android.graphics.Typeface.BOLD);
            t.setMaxLines(2);
            card.addView(t);
        }
        if (!popup.message.isEmpty()) {
            TextView m = text(c, popup.message, 15, color(j.optString("text_color"), Color.WHITE));
            m.setPadding(0, px(4), 0, 0);
            if (banner) { // scrolling ticker
                m.setSingleLine(true);
                m.setEllipsize(TextUtils.TruncateAt.MARQUEE);
                m.setMarqueeRepeatLimit(-1);
                m.setSelected(true);
            } else m.setMaxLines(10);
            card.addView(m, new LinearLayout.LayoutParams(-1, -2));
        }

        String video = j.optString("video_url"), image = j.optString("image_url");
        if (!video.isEmpty() || !image.isEmpty()) {
            media = new MediaBox(c);
            int inner = width - px(28);
            int h = Math.min(inner * 9 / 16, screenH * 55 / 100);
            LinearLayout.LayoutParams lp = full ? new LinearLayout.LayoutParams(-1, 0, 1) : new LinearLayout.LayoutParams(-1, h);
            lp.topMargin = px(8);
            card.addView(media, lp);
            if (!video.isEmpty()) {
                if (j.optString("video_type").equals("mjpeg")) media.mjpeg(video);
                else media.video(video, j.optBoolean("mute", true), j.optString("fallback_url"));
            } else media.image(image, j.optInt("image_refresh", 0));
        }

        if (j.has("progress")) {
            ProgressBar b = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
            b.setMax(100);
            b.setProgress(j.optInt("progress"));
            b.getProgressDrawable().setColorFilter(accent(), android.graphics.PorterDuff.Mode.SRC_IN);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(10));
            lp.topMargin = px(8);
            card.addView(b, lp);
        }

        if (!popup.buttons.isEmpty()) buttons(c, card);

        if (popup.duration > 0 && j.optBoolean("countdown", true)) {
            View bar = new View(c);
            bar.setBackgroundColor(accent());
            bar.setPivotX(0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(3));
            lp.topMargin = px(10);
            card.addView(bar, lp);
            ObjectAnimator a = ObjectAnimator.ofFloat(bar, "scaleX", 1f, 0f);
            a.setDuration(popup.duration * 1000L);
            a.setInterpolator(new LinearInterpolator());
            a.start();
        }
    }

    private void backdrop(final View card, final String source, final int alpha, int bg, final int border) {
        int percent = Math.min(100, Math.max(0, popup.json.optInt("image_dim", 45)));
        final int dim = (bg & 0x00ffffff) | (Math.round(percent * alpha / 100f) << 24);
        new Thread() { public void run() {
            try {
                final android.graphics.Bitmap b = Backdrop.load(source);
                if (b != null) card.post(new Runnable() { public void run() {
                    int l = card.getPaddingLeft(), t = card.getPaddingTop(), r = card.getPaddingRight(), bottom = card.getPaddingBottom();
                    card.setBackground(new Backdrop(b, alpha, dim, accent(), px(border), px(14)));
                    card.setPadding(l, t, r, bottom);
                }});
            } catch (Exception ignored) { /* the plain background stays */ }
        }}.start();
    }

    private void buttons(final Context c, LinearLayout card) {
        LinearLayout row = null;
        int n = popup.buttons.size();
        int perRow = popup.size.equals("small") ? 1 : n == 4 ? 2 : 3;
        String def = popup.json.optString("default_button");
        for (int i = 0; i < n; i++) {
            if (i % perRow == 0) {
                row = new LinearLayout(c);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = px(8);
                card.addView(row, lp);
            }
            final Popup.Button b = popup.buttons.get(i);
            final TextView v = text(c, b.label, 15, Color.WHITE);
            v.setGravity(Gravity.CENTER);
            v.setPadding(px(8), px(8), px(8), px(8));
            int base = color(b.color, 0xff374151);
            StateListDrawable s = new StateListDrawable();
            s.addState(new int[]{android.R.attr.state_focused}, shape(base, Color.WHITE, 3, 8));
            s.addState(new int[]{}, shape((base & 0x00ffffff) | 0x99000000, Color.TRANSPARENT, 0, 8));
            v.setBackground(s);
            v.setFocusable(true);
            v.setClickable(true);
            v.setOnClickListener(new OnClickListener() {
                private boolean armed;
                public void onClick(View view) {
                    if (b.confirm && !armed) {
                        armed = true;
                        v.setText(Prefs.localized(c, popup.language).getString(R.string.confirm));
                        return;
                    }
                    listener.answer(b, b.id);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.setMargins(px(3), 0, px(3), 0);
            row.addView(v, lp);
            if (first == null) first = v;
            if (b.id.equals(def)) preferred = v;
        }
    }

    void focusDefault() {
        View v = preferred != null ? preferred : first;
        if (v != null) { v.setFocusableInTouchMode(true); v.requestFocus(); }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP) listener.answer(null, "back");
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    void release() { if (media != null) media.release(); }
}
