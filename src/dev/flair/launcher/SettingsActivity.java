package dev.flair.launcher;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/** Material 3 Expressive look built from framework views: dynamic (wallpaper) colours, grouped cards, thick sliders. */
public class SettingsActivity extends Activity {
    private SharedPreferences sp;
    private boolean dark;
    // M3 colour roles, from the system's Monet palette
    private int primary, onPrimary, secContainer, onSecContainer, surface, container, containerHigh, onSurface, onSurfaceVar, outline;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        sp = getSharedPreferences(Prefs.FILE, MODE_PRIVATE); // the launcher reads these through PrefsProvider
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        primary = c(dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
        onPrimary = c(dark ? android.R.color.system_accent1_800 : android.R.color.system_accent1_0);
        secContainer = c(dark ? android.R.color.system_accent2_700 : android.R.color.system_accent2_100);
        onSecContainer = c(dark ? android.R.color.system_accent2_100 : android.R.color.system_accent2_900);
        surface = c(dark ? android.R.color.system_neutral1_900 : android.R.color.system_neutral1_10);
        container = c(dark ? android.R.color.system_neutral1_800 : android.R.color.system_neutral1_50);
        containerHigh = c(dark ? android.R.color.system_neutral1_700 : android.R.color.system_neutral1_100);
        onSurface = c(dark ? android.R.color.system_neutral1_100 : android.R.color.system_neutral1_900);
        onSurfaceVar = c(dark ? android.R.color.system_neutral2_200 : android.R.color.system_neutral2_700);
        outline = c(dark ? android.R.color.system_neutral2_400 : android.R.color.system_neutral2_500);
        Window w = getWindow();
        w.setStatusBarColor(surface);
        w.setNavigationBarColor(surface);
        int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        build(); // the insets controller only exists once there is content
        w.getInsetsController().setSystemBarsAppearance(dark ? 0 : light, light);
    }

    private void build() {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(8), dp(16), dp(32));
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(surface);
        // Readable column on a wide tablet screen, centred.
        int width = Math.min(getResources().getDisplayMetrics().widthPixels, dp(720));
        scroll.addView(list, new android.widget.FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        setContentView(scroll);

        TextView hero = text("Launcher\nFlair", 48, onSurface, 600);
        hero.setLineSpacing(0, 0.9f);
        hero.setPadding(dp(8), dp(40), dp(8), dp(4));
        list.addView(hero);
        TextView tag = text("Animation tweaks for the HyperOS tablet launcher only", 16, onSurfaceVar, 400);
        tag.setPadding(dp(8), 0, dp(8), dp(8));
        list.addView(tag);

        group(list, "Unlock",
                toggle(Prefs.DOCK, "Dock slides in", "Applies on the next unlock"),
                toggle(Prefs.ALWAYS_ON, "Always-on fly-in", "Ignores the hidden setting and device blacklist · restart launcher"),
                slider(Prefs.DAMPING, "Damping", "Lower = bouncier (also drives the dock)", 0.3f, 1.5f, Prefs.D_DAMPING),
                slider(Prefs.RESPONSE, "Response", "Seconds · lower = faster (also drives the dock)", 0.1f, 2f, Prefs.D_RESPONSE),
                slider(Prefs.DEPTH, "Depth", "How far back the icons start", 0.2f, 3f, Prefs.D_DEPTH),
                slider(Prefs.STAGGER, "Stagger", "0 = all at once (stock), higher = ripple from the centre, dock last", 0f, 3f, Prefs.D_STAGGER));

        group(list, "Transitions",
                slider(Prefs.APP_RESPONSE, "App open/close", "Higher = slower · stock 1.2", 0.5f, 3f, Prefs.D_APP_RESPONSE),
                slider(Prefs.TRANSITION, "Home transition ratio", "Multiplies spring times · 1.0 stock, 0.8 snappier Lite timing", 0.3f, 1.5f, Prefs.D_TRANSITION),
                toggle(Prefs.FULL_ANIM, "Full animations", "Un-Lite: apps shrink into their icon, dock slides with apps · restart launcher"),
                toggle(Prefs.BLUR, "Blur and wallpaper zoom", "Folders and recents blur · restart launcher; wallpaper zoom also needs a wallpaper re-apply or reboot"));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setPadding(0, dp(24), 0, 0);
        buttons.addView(pill("Reset", secContainer, onSecContainer, () -> { sp.edit().clear().apply(); build(); }), weighted(0, 4));
        buttons.addView(pill("Restart launcher", primary, onPrimary, this::restartLauncher), weighted(4, 0));
        list.addView(buttons);
    }

    /** Section label plus a column of cards that share one rounded outline: big outer corners, small inner ones. */
    private void group(LinearLayout list, String title, View... rows) {
        TextView label = text(title, 15, primary, 600);
        label.setPadding(dp(8), dp(28), dp(8), dp(10));
        list.addView(label);
        for (int i = 0; i < rows.length; i++) {
            float top = dp(i == 0 ? 28 : 6), bottom = dp(i == rows.length - 1 ? 28 : 6);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(container);
            shape.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
            rows[i].setBackground(new RippleDrawable(ColorStateList.valueOf(onSurface & 0x1FFFFFFF), shape, null));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = i == 0 ? 0 : dp(3);
            list.addView(rows[i], lp);
        }
    }

    private View toggle(String key, String title, String hint) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(18), dp(16), dp(18));
        row.addView(texts(title, hint), weighted(0, dp(16)));
        M3Switch s = new M3Switch(this, primary, onPrimary, containerHigh, outline, outline);
        s.setChecked(sp.getBoolean(key, true), false);
        row.addView(s);
        row.setContentDescription(title);
        row.setOnClickListener(v -> {
            s.setChecked(!s.isChecked(), true);
            sp.edit().putBoolean(key, s.isChecked()).apply();
        });
        return row;
    }

    private View slider(String key, String title, String hint, float min, float max, float def) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(20), dp(18), dp(20), dp(12));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(texts(title, hint), weighted(0, dp(12)));
        TextView value = text("", 14, onSecContainer, 600);
        value.setPadding(dp(14), dp(6), dp(14), dp(6));
        value.setBackground(rounded(secContainer, 100, 0));
        head.addView(value);
        row.addView(head);

        SeekBar bar = new SeekBar(this);
        bar.setMax(1000);
        bar.setBackground(null);
        bar.setSplitTrack(true); // leaves a gap either side of the handle, like the M3 Expressive slider
        bar.setMinHeight(dp(16));
        bar.setMaxHeight(dp(16));
        bar.setPadding(dp(8), dp(12), dp(8), dp(4));
        ClipDrawable active = new ClipDrawable(rounded(primary, 8, 0), Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable track = new LayerDrawable(new Drawable[]{rounded(secContainer, 8, 0), active});
        track.setId(0, android.R.id.background);
        track.setId(1, android.R.id.progress);
        bar.setProgressDrawable(track);
        GradientDrawable handle = rounded(primary, 2, 0);
        handle.setSize(dp(4), dp(44));
        bar.setThumb(new InsetDrawable(handle, dp(6), 0, dp(6), 0));
        bar.setThumbOffset(dp(8));
        float v = sp.getFloat(key, def);
        bar.setProgress(Math.round((v - min) / (max - min) * 1000));
        value.setText(fmt(v));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            float value(int p) { return Math.round((min + p / 1000f * (max - min)) * 100) / 100f; }
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { value.setText(fmt(value(p))); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { sp.edit().putFloat(key, value(s.getProgress())).apply(); }
        });
        row.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private View pill(String label, int bg, int fg, Runnable r) {
        TextView b = text(label, 16, fg, 600);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(64));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(fg & 0x2FFFFFFF), rounded(bg, 100, 0), null));
        b.setOnClickListener(v -> r.run());
        return b;
    }

    // --- drawing helpers -----------------------------------------------------------------------

    private LinearLayout texts(String title, String hint) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 18, onSurface, 500));
        TextView h = text(hint, 14, onSurfaceVar, 400);
        h.setPadding(0, dp(2), 0, 0);
        col.addView(h);
        return col;
    }

    private TextView text(String s, int sp, int color, int weight) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        return t;
    }

    private GradientDrawable rounded(int color, int radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) g.setStroke(dp(2), strokeColor);
        return g;
    }

    private static LinearLayout.LayoutParams weighted(int left, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.leftMargin = left;
        lp.rightMargin = right;
        return lp;
    }

    private void restartLauncher() {
        new Thread(() -> {
            int rc;
            try { rc = Runtime.getRuntime().exec(new String[]{"su", "-c", "am force-stop com.miui.home"}).waitFor(); }
            catch (Exception e) { rc = -1; }
            int code = rc;
            runOnUiThread(() -> toast(code == 0 ? "Launcher restarted" : "Needs root: grant it in Magisk"));
        }).start();
    }

    private int c(int id) { return getColor(id); }
    private static String fmt(float v) { return String.format(java.util.Locale.US, "%.2f", v); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
