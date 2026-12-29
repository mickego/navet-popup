package se.navet.popup.tasker;

import android.app.Activity;
import android.content.*;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.*;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.util.*;

/** The form, modelled on the Home Assistant blueprint: one popup, up to four choices. */
public class EditActivity extends Activity {
    private static final String TASKER = "net.dinglisch.android.tasker";
    private static final String[] POSITIONS = {"top_left", "top_center", "top_right", "center_left", "center",
            "center_right", "bottom_left", "bottom_center", "bottom_right"};
    private static final String[] SIZES = {"small", "medium", "large", "fullscreen", "banner"};
    private static final String[] STYLES = {"info", "success", "warning", "alarm"};
    private static final String[] SOUNDS = {"none", "chime", "alarm"};

    private final Map<String, View> fields = new HashMap<String, View>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout form;
    private Spinner templates;
    private EditText templateName;
    private boolean fromTasker;
    private String bgFile = "";
    private TextView bgStatus;
    private NsdManager.DiscoveryListener discovery;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        fromTasker = "com.twofortyfouram.locale.intent.action.EDIT_SETTING".equals(getIntent().getAction());
        setTitle(R.string.app_name);
        form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        form.setPadding(pad, pad, pad, pad);
        form.setFocusableInTouchMode(true);
        build();
        ScrollView s = new ScrollView(this);
        s.addView(form);
        setContentView(s);

        SharedPreferences last = getSharedPreferences("navet", MODE_PRIVATE);
        Bundle saved = state != null ? state.getBundle("form")
                : getIntent().getBundleExtra(FireReceiver.BUNDLE);
        if (saved != null) for (String k : Tv.KEYS) set(k, saved.getString(k, ""));
        else {
            set("host", last.getString("host", ""));
            set("code", last.getString("code", ""));
            set("position", "top_right");
            set("size", "medium");
            set("duration", "30");
            set("wait", "true");
        }
        refreshTemplates("");
    }

    private void label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setPadding(0, 16, 0, 0);
        form.addView(t);
    }

    private EditText edit(String key, String label, int type) {
        label(label);
        EditText e = new EditText(this);
        e.setInputType(type);
        form.addView(e, new LinearLayout.LayoutParams(-1, -2));
        if (key != null) fields.put(key, e);
        return e;
    }

    private void edit(String key, int label) { edit(key, getString(label), InputType.TYPE_CLASS_TEXT); }

    private Spinner spinner(List<String> items) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        form.addView(s, new LinearLayout.LayoutParams(-1, -2));
        return s;
    }

    private void choose(String key, int label, String[] values) {
        label(getString(label));
        Spinner s = spinner(Arrays.asList(values));
        s.setTag(values);
        fields.put(key, s);
    }

    private void check(String key, int label) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        form.addView(c);
        fields.put(key, c);
    }

    private void button(int label, final Runnable r) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        form.addView(b, new LinearLayout.LayoutParams(-1, -2));
    }

    private void build() {
        edit("host", getString(R.string.tv), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        button(R.string.find, new Runnable() { public void run() { find(); } });
        edit("code", getString(R.string.code), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);

        label(getString(R.string.template));
        templates = spinner(new ArrayList<String>());
        templates.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            private int previous = -1;
            public void onItemSelected(AdapterView<?> p, View v, int position, long id) {
                if (position > 0 && position != previous) load((String) p.getItemAtPosition(position));
                previous = position;
            }
            public void onNothingSelected(AdapterView<?> p) { }
        });

        label(getString(R.string.hint));
        edit("title", R.string.title);
        edit("message", R.string.message);
        edit("icon", R.string.icon);
        choose("position", R.string.position, POSITIONS);
        choose("size", R.string.size, SIZES);
        choose("style", R.string.style, STYLES);
        choose("sound", R.string.sound, SOUNDS);
        colour("color", getString(R.string.accent));
        colour("text_color", getString(R.string.text_color));
        colour("background", getString(R.string.background));
        edit("opacity", R.string.opacity);
        edit("bg_image", R.string.bg_image);
        button(R.string.pick_picture, new Runnable() { public void run() {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 1);
        }});
        button(R.string.remove_picture, new Runnable() { public void run() { set("bg_file", ""); } });
        bgStatus = new TextView(this);
        form.addView(bgStatus);
        edit("image_dim", R.string.image_dim);
        // Text keyboards, so that Tasker variables can be typed.
        edit("duration", R.string.duration);
        edit("tts", R.string.tts);
        edit("progress", R.string.progress);
        for (int i = 1; i <= 4; i++) {
            edit("c" + i, getString(R.string.choice).replace("%d", "" + i), InputType.TYPE_CLASS_TEXT);
            check("k" + i, R.string.confirm);
            colour("col" + i, getString(R.string.button_color).replace("%d", "" + i));
        }
        edit("default_choice", R.string.default_choice);
        edit("timeout_choice", R.string.timeout_choice);
        check("wait", R.string.wait);

        button(R.string.test, new Runnable() { public void run() { test(); } });
        if (fromTasker) button(R.string.done, new Runnable() { public void run() { done(); } });

        templateName = edit(null, getString(R.string.template_name), InputType.TYPE_CLASS_TEXT);
        button(R.string.save_template, new Runnable() { public void run() { saveTemplate(); } });
        button(R.string.delete_template, new Runnable() { public void run() { deleteTemplate(); } });
    }

    /** A text field for #RRGGBB with a row of ready-made colours under it. */
    private void colour(String key, String label) {
        final EditText field = edit(key, label, InputType.TYPE_CLASS_TEXT);
        field.setHint("#RRGGBB");
        LinearLayout row = new LinearLayout(this);
        final String[] colours = {"", "#FFFFFF", "#000000", "#38BDF8", "#1D4ED8", "#15803D", "#F59E0B", "#B91C1C", "#7E22CE"};
        for (final String c : colours) {
            TextView t = new TextView(this);
            t.setText(c.isEmpty() ? "\u2715" : "");
            t.setGravity(android.view.Gravity.CENTER);
            if (!c.isEmpty()) t.setBackgroundColor(android.graphics.Color.parseColor(c));
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { field.setText(c); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Math.round(32 * getResources().getDisplayMetrics().density), 1);
            lp.setMargins(3, 3, 3, 3);
            row.addView(t, lp);
        }
        form.addView(row);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != 1 || result != RESULT_OK || data == null) return;
        try { set("bg_file", Picture.save(this, data.getData())); }
        catch (Exception e) { toast(getString(R.string.failed).replace("%s", String.valueOf(e.getMessage()))); }
    }

    private String get(String key) {
        if (key.equals("bg_file")) return bgFile;
        View v = fields.get(key);
        if (v instanceof CheckBox) return ((CheckBox) v).isChecked() ? "true" : "";
        if (v instanceof Spinner) return (String) ((Spinner) v).getSelectedItem();
        return ((EditText) v).getText().toString().trim();
    }

    private void set(String key, String value) {
        if (key.equals("bg_file")) {
            bgFile = value;
            bgStatus.setText(value.isEmpty() ? R.string.no_picture : R.string.has_picture);
            return;
        }
        View v = fields.get(key);
        if (v instanceof CheckBox) ((CheckBox) v).setChecked(value.equals("true"));
        else if (v instanceof Spinner) {
            int i = Arrays.asList((String[]) v.getTag()).indexOf(value);
            ((Spinner) v).setSelection(Math.max(0, i));
        } else ((EditText) v).setText(value);
    }

    private Bundle bundle() {
        Bundle b = new Bundle();
        for (String k : Tv.KEYS) b.putString(k, get(k));
        return b;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBundle("form", bundle());
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private boolean ready() {
        if (!get("host").isEmpty() && !get("code").isEmpty()) {
            getSharedPreferences("navet", MODE_PRIVATE).edit()
                    .putString("host", get("host")).putString("code", get("code")).apply();
            return true;
        }
        toast(getString(R.string.need));
        return false;
    }

    private void test() {
        if (!ready()) return;
        final Bundle b = bundle();
        new Thread() { public void run() {
            String result;
            try {
                final String picture = Picture.dataUri(EditActivity.this, b.getString("bg_file", ""));
                Tv.run(new Tv.Values() { public String get(String k) {
                    return k.equals("bg_data") ? picture : b.getString(k, "");
                } }, false);
                result = getString(R.string.sent);
            } catch (Exception e) { result = getString(R.string.failed).replace("%s", String.valueOf(e.getMessage())); }
            final String text = result;
            main.post(new Runnable() { public void run() { toast(text); } });
        }}.start();
    }

    /** Hands the settings back to Tasker. */
    private void done() {
        if (!ready()) return;
        Bundle b = bundle();
        // Fields in which Tasker shall replace %variables when the action runs.
        b.putString("net.dinglisch.android.tasker.extras.VARIABLE_REPLACE_KEYS",
                "host code title message icon duration tts progress c1 c2 c3 c4 default_choice timeout_choice"
                        + " color text_color background opacity bg_image image_dim col1 col2 col3 col4");
        String blurb = get("title") + (get("message").isEmpty() ? "" : " – " + get("message"));
        for (int i = 1; i <= 4; i++) if (!get("c" + i).isEmpty()) blurb += "\n" + i + ": " + get("c" + i);
        Intent result = new Intent().putExtra(FireReceiver.BUNDLE, b)
                .putExtra("com.twofortyfouram.locale.intent.extra.BLURB", blurb);
        // Ask Tasker to wait for the answer.
        result.putExtra("net.dinglisch.android.tasker.extras.REQUESTED_TIMEOUT",
                get("wait").equals("true") ? Tv.waitMillis(Tv.number(get("duration"), 600)) + 15000 : 30000);
        result.putExtra(TASKER + ".RELEVANT_VARIABLES", new String[]{
                "%np_answer\nAnswer\nchoice1–choice4, ok, timeout, back, dismissed, no_answer",
                "%np_label\nAnswer text\nText of the chosen button"});
        setResult(RESULT_OK, result);
        finish();
    }

    // ---- templates, stored on the phone ----
    private JSONObject stored() {
        try {
            String s = getSharedPreferences("navet", MODE_PRIVATE).getString("templates", null);
            if (s != null) return new JSONObject(s);
            boolean sv = getResources().getConfiguration().locale.getLanguage().equals("sv");
            JSONObject all = new JSONObject();
            all.put(sv ? "Dörrklocka" : "Doorbell", new JSONObject().put("title", sv ? "Det ringer på dörren" : "Someone is at the door")
                    .put("icon", "🔔").put("position", "bottom_right").put("size", "large").put("duration", "30")
                    .put("sound", "chime").put("c1", sv ? "Jag kommer" : "Coming").put("c2", sv ? "Ignorera" : "Ignore").put("wait", "true"));
            all.put(sv ? "Fråga Ja/Nej" : "Ask Yes/No", new JSONObject().put("title", sv ? "Fråga" : "Question")
                    .put("position", "center").put("duration", "60").put("c1", sv ? "Ja" : "Yes").put("c2", sv ? "Nej" : "No").put("wait", "true"));
            all.put(sv ? "Lågt batteri" : "Low battery", new JSONObject().put("title", sv ? "Lågt batteri" : "Low battery")
                    .put("message", "%BATT %").put("icon", "🔋").put("style", "warning").put("duration", "15"));
            return all;
        } catch (JSONException e) { return new JSONObject(); }
    }

    private void store(JSONObject all) {
        getSharedPreferences("navet", MODE_PRIVATE).edit().putString("templates", all.toString()).apply();
    }

    private void refreshTemplates(String selected) {
        List<String> names = new ArrayList<String>();
        for (Iterator<String> i = stored().keys(); i.hasNext(); ) names.add(i.next());
        Collections.sort(names);
        names.add(0, getString(R.string.none));
        @SuppressWarnings("unchecked") ArrayAdapter<String> a = (ArrayAdapter<String>) templates.getAdapter();
        a.clear();
        a.addAll(names);
        templates.setSelection(Math.max(0, names.indexOf(selected)));
    }

    private void load(String name) {
        JSONObject t = stored().optJSONObject(name);
        if (t == null) return;
        for (String k : Tv.KEYS)
            if (!k.equals("host") && !k.equals("code")) set(k, t.optString(k));
        templateName.setText(name);
    }

    private void saveTemplate() {
        String name = templateName.getText().toString().trim();
        if (name.isEmpty()) { templateName.requestFocus(); return; }
        try {
            JSONObject t = new JSONObject();
            for (String k : Tv.KEYS) // never store the pairing code in a template
                if (!k.equals("host") && !k.equals("code")) t.put(k, get(k));
            store(stored().put(name, t));
            refreshTemplates(name);
        } catch (JSONException e) { toast(e.getMessage()); }
    }

    private void deleteTemplate() {
        if (templates.getSelectedItemPosition() <= 0) return;
        JSONObject all = stored();
        all.remove((String) templates.getSelectedItem());
        store(all);
        refreshTemplates("");
    }

    // ---- find the TV on the network ----
    private void stopSearch() {
        if (discovery == null) return;
        try { ((NsdManager) getSystemService(NSD_SERVICE)).stopServiceDiscovery(discovery); }
        catch (Exception ignored) { }
        discovery = null;
    }

    private void find() {
        stopSearch();
        final NsdManager nsd = (NsdManager) getSystemService(NSD_SERVICE);
        toast(getString(R.string.searching));
        discovery = new NsdManager.DiscoveryListener() {
            public void onStartDiscoveryFailed(String t, int c) { }
            public void onStopDiscoveryFailed(String t, int c) { }
            public void onDiscoveryStarted(String t) { }
            public void onDiscoveryStopped(String t) { }
            public void onServiceLost(NsdServiceInfo s) { }
            public void onServiceFound(NsdServiceInfo service) {
                nsd.resolveService(service, new NsdManager.ResolveListener() {
                    public void onResolveFailed(NsdServiceInfo s, int code) { }
                    public void onServiceResolved(final NsdServiceInfo s) {
                        main.post(new Runnable() { public void run() {
                            if (discovery == null) return;
                            set("host", s.getHost().getHostAddress());
                            toast(s.getServiceName());
                            stopSearch();
                        }});
                    }
                });
            }
        };
        final NsdManager.DiscoveryListener mine = discovery;
        nsd.discoverServices("_navetpopup._tcp.", NsdManager.PROTOCOL_DNS_SD, discovery);
        main.postDelayed(new Runnable() { public void run() {
            if (discovery == mine) { stopSearch(); toast(getString(R.string.not_found)); }
        }}, 8000);
    }

    @Override
    protected void onDestroy() {
        stopSearch();
        super.onDestroy();
    }
}
