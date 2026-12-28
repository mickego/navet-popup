package se.navet.popup;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.*;
import java.util.*;

/** The user guide inside the app: chapters to the left, text to the right. */
public class HelpActivity extends Activity {
    private final List<String> chapters = new ArrayList<String>();
    private final List<List<String>> texts = new ArrayList<List<String>>();
    private LinearLayout page;
    private ScrollView scroll;
    private float unit;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        unit = getResources().getDisplayMetrics().density;
        load();

        boolean narrow = getResources().getConfiguration().screenWidthDp < 600; // phones
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(narrow ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        root.setPadding(dp(24), dp(16), dp(24), dp(16));

        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        ScrollView menuScroll = new ScrollView(this);
        menuScroll.addView(menu);
        root.addView(menuScroll, narrow ? new LinearLayout.LayoutParams(-1, 0, 1) : new LinearLayout.LayoutParams(0, -1, 1));

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(narrow ? 0 : 16), 0, 0, 0);
        scroll = new ScrollView(this);
        scroll.addView(page);
        root.addView(scroll, narrow ? new LinearLayout.LayoutParams(-1, 0, 2) : new LinearLayout.LayoutParams(0, -1, 2.6f));

        for (int i = 0; i < chapters.size(); i++) {
            final int index = i;
            TextView t = text(chapters.get(i), 15, Color.WHITE);
            t.setPadding(dp(10), dp(8), dp(10), dp(8));
            t.setFocusable(true);
            t.setClickable(true);
            t.setBackground(highlight(0xff0369a1));
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { open(index); } });
            t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                public void onFocusChange(View v, boolean focused) { if (focused) open(index); }
            });
            menu.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        setContentView(root);
        if (!chapters.isEmpty()) {
            open(0);
            menu.getChildAt(0).requestFocus();
        }
    }

    private int dp(int v) { return Math.round(v * unit); }

    private StateListDrawable highlight(int color) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(color));
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private void load() {
        Context c = Prefs.localized(this, "auto");
        String lang = c.getResources().getConfiguration().locale.getLanguage();
        String file = lang.equals("sv") ? "guide_sv.md" : "guide_en.md";
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open(file), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("## ")) {
                    chapters.add(line.substring(3));
                    texts.add(new ArrayList<String>());
                } else if (!texts.isEmpty()) texts.get(texts.size() - 1).add(line);
            }
            r.close();
        } catch (IOException ignored) { }
    }

    /** Every paragraph can take focus, so the remote's arrows scroll the page. */
    private void add(String s, boolean code) {
        TextView t = text(s, code ? 13 : 15, code ? 0xffbae6fd : Color.WHITE);
        if (code) t.setTypeface(Typeface.MONOSPACE);
        t.setPadding(dp(8), dp(5), dp(8), dp(5));
        t.setFocusable(true);
        t.setBackground(highlight(0x33ffffff));
        page.addView(t, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void open(int index) {
        page.removeAllViews();
        TextView head = text(chapters.get(index), 22, 0xff38bdf8);
        head.setPadding(dp(8), 0, dp(8), dp(8));
        page.addView(head);
        StringBuilder code = null;
        for (String line : texts.get(index)) {
            if (line.startsWith("```")) {
                if (code == null) code = new StringBuilder();
                else { add(code.toString(), true); code = null; }
            } else if (code != null) {
                if (code.length() > 0) code.append('\n');
                code.append(line);
            } else if (line.startsWith("- ")) add("\u2022 " + line.substring(2), false);
            else if (!line.trim().isEmpty()) add(line, false);
        }
        scroll.scrollTo(0, 0);
    }
}
