package alastor.monet;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

/** Levi 1.7 builds the entire menu from eight color roles per preset. */
final class Menu17 {
    private final Activity activity;
    private final SharedPreferences prefs;
    private final SharedPreferences appearance;
    private final int[] darkRow, lightRow, originalDark, originalLight;
    private final Constructor<?> themeConstructor;
    private final Method rebuild, setPalette, palette;
    private final Field hostPrefs, selected, accent, text;
    private final int logoId, paletteRowId;
    private long nextCheck;
    private int tile, glyph;
    private View content;
    private LinearLayout controls;
    private ImageView logo;
    private final Icon sidebar = new Icon();
    private final Icon button = new Icon();

    Menu17(Activity activity, SharedPreferences prefs, Class<?> overlay) throws Exception {
        this.activity = activity;
        this.prefs = prefs;
        String prefix = overlay.getPackage().getName() + ".";
        Class<?> colors = Class.forName(prefix + "ModMenuTheme");
        Class<?> settings = Class.forName(prefix + "ModMenuPreferences");
        Method getRow = method(colors, "colors", int.class, boolean.class);
        if (!"graphite".equals(((String[]) field(colors, "PRESET_IDS").get(null))[0]))
            throw new IllegalStateException("Unexpected first menu preset");
        darkRow = (int[]) getRow.invoke(null, 0, true);
        lightRow = (int[]) getRow.invoke(null, 0, false);
        if (darkRow == lightRow || darkRow.length != 8 || lightRow.length != 8)
            throw new IllegalStateException("Unexpected menu palette format");
        originalDark = darkRow.clone();
        originalLight = lightRow.clone();
        themeConstructor = colors.getDeclaredConstructor(Context.class);
        themeConstructor.setAccessible(true);
        selected = field(colors, "selected");
        accent = field(colors, "accent");
        text = field(colors, "text");
        hostPrefs = field(overlay, "preferences");
        rebuild = method(overlay, "rebuildAppearance");
        setPalette = method(settings, "setPalette", int.class);
        palette = method(settings, "palette");
        logoId = resource("mod_menu_logo");
        paletteRowId = resource("setting_menu_palette");
        appearance = activity.getSharedPreferences("mod_menu_wind_appearance", Context.MODE_PRIVATE);
        if (!prefs.getBoolean("migrated_17", false)) {
            if (prefs.contains("mode") && !appearance.contains("theme")) {
                String old = prefs.getString("mode", "system");
                int mode = "light".equals(old) ? 2 : "system".equals(old) ? 0 : 1;
                appearance.edit().putInt("theme", mode).apply();
            }
            prefs.edit().putBoolean("migrated_17", true).apply();
        }
    }

    private int resource(String name) {
        int id = activity.getResources().getIdentifier(name, "id", "org.levimc.launcher");
        if (id == 0) throw new IllegalStateException("Missing menu resource " + name);
        return id;
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Method method(Class<?> owner, String name, Class<?>... args) throws Exception {
        Method m = owner.getDeclaredMethod(name, args);
        m.setAccessible(true);
        return m;
    }

    private boolean amoled() {
        return prefs.getBoolean("amoled_17", "amoled".equals(prefs.getString("mode", "system")));
    }

    private boolean graphite(Object menu) throws Exception {
        return (Integer) palette.invoke(hostPrefs.get(menu)) == 0;
    }

    private static int[] row(MonetMenu.Theme t) {
        return new int[]{t.surface, t.side, t.high, t.secondary, t.outline, t.text, t.muted, t.primary};
    }

    private boolean updateRows() {
        boolean dynamic = prefs.getBoolean("dynamic", true);
        int[] dark = row(new MonetMenu.Theme(activity, true, amoled(), dynamic));
        int[] light = row(new MonetMenu.Theme(activity, false, false, dynamic));
        boolean changed = !Arrays.equals(darkRow, dark) || !Arrays.equals(lightRow, light);
        if (changed) {
            System.arraycopy(dark, 0, darkRow, 0, dark.length);
            System.arraycopy(light, 0, lightRow, 0, light.length);
        }
        return changed;
    }

    void tick(Object menu, View root, ImageView fab) throws Exception {
        View child = root instanceof ViewGroup ? ((ViewGroup) root).getChildAt(0) : null;
        boolean rebuilt = child != content;
        long now = SystemClock.uptimeMillis();
        if (rebuilt || now >= nextCheck) {
            nextCheck = now + 1500;
            boolean changed = updateRows();
            if (changed && child != null && graphite(menu)) rebuild.invoke(menu);
            Object hostTheme = themeConstructor.newInstance(activity);
            tile = selected.getInt(hostTheme);
            glyph = accent.getInt(hostTheme);
            if (Palette.contrast(glyph, tile) < 4.5) glyph = Palette.readable(text.getInt(hostTheme), tile);
        }
        if (rebuilt) {
            content = child;
            removeControls();
            logo = child == null ? null : child.findViewById(logoId);
            if (child != null) installControls(menu, child);
        }
        sidebar.apply(logo, tile, glyph);
        button.apply(fab, tile, glyph);
    }

    private void installControls(Object menu, View child) throws Exception {
        View anchor = child.findViewById(paletteRowId);
        if (anchor == null || !(anchor.getParent() instanceof LinearLayout)) return;
        LinearLayout page = (LinearLayout) anchor.getParent();
        Context context = page.getContext();
        controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(8 * context.getResources().getDisplayMetrics().density);
        controls.setPadding(pad, pad, pad, pad);
        page.addView(controls, 0, new LinearLayout.LayoutParams(-1, -2));
        if (!graphite(menu)) {
            Button use = new Button(context);
            use.setAllCaps(false);
            use.setText("Use Material You");
            controls.addView(use);
            addUtilities(context);
            use.setOnClickListener(v -> {
                try {
                    setPalette.invoke(hostPrefs.get(menu), 0);
                    rebuild.invoke(menu);
                } catch (ReflectiveOperationException e) { MonetMenu.fail(e); }
            });
            return;
        }
        Object hostTheme = themeConstructor.newInstance(context);
        int foreground = text.getInt(hostTheme), active = accent.getInt(hostTheme);
        TextView title = new TextView(context);
        title.setText("Material You · Graphite");
        title.setTextSize(14);
        title.setTextColor(foreground);
        controls.addView(title);
        if (Build.VERSION.SDK_INT >= 31)
            toggle(context, "Wallpaper colors", "dynamic", prefs.getBoolean("dynamic", true), foreground, active);
        toggle(context, "AMOLED in dark mode", "amoled_17", amoled(), foreground, active);
        addUtilities(context);
    }

    private void addUtilities(Context context) {
        Utilities u = MonetMenu.utilities();
        if (u == null || controls == null) return;
        try {
            Object hostTheme = themeConstructor.newInstance(context);
            int fg = text.getInt(hostTheme);
            controls.addView(u.panel(context, fg, (fg & 0xffffff) | 0xb3000000, accent.getInt(hostTheme)),
                    new LinearLayout.LayoutParams(-1, -2));
        } catch (ReflectiveOperationException | RuntimeException e) {
            android.util.Log.w("MonetMenu", "Utilities panel skipped", e);
        }
    }

    private void toggle(Context context, String label, String key, boolean checked, int foreground, int active) {
        Switch control = new Switch(context);
        control.setText(label);
        control.setTextColor(foreground);
        control.setTextSize(13);
        control.setMinHeight(Math.round(44 * context.getResources().getDisplayMetrics().density));
        int[][] states = {{android.R.attr.state_checked}, {}};
        control.setThumbTintList(new ColorStateList(states, new int[]{active, foreground}));
        control.setTrackTintList(new ColorStateList(states, new int[]{(active & 0xffffff) | 0x80000000, (foreground & 0xffffff) | 0x55000000}));
        control.setChecked(checked);
        control.setOnCheckedChangeListener((view, on) -> {
            prefs.edit().putBoolean(key, on).apply();
            nextCheck = 0;
        });
        controls.addView(control, new LinearLayout.LayoutParams(-1, -2));
    }

    private void removeControls() {
        if (controls != null && controls.getParent() instanceof ViewGroup)
            ((ViewGroup) controls.getParent()).removeView(controls);
        controls = null;
    }

    void close() {
        System.arraycopy(originalDark, 0, darkRow, 0, darkRow.length);
        System.arraycopy(originalLight, 0, lightRow, 0, lightRow.length);
        removeControls();
        sidebar.restore();
        button.restore();
        content = null;
        logo = null;
    }

    /** Tint the existing leaf and ripple so Levi retains sizing, shape, and the transparent button option. */
    private static final class Icon {
        private ImageView view;
        private ColorStateList previousImage, previousBackground, appliedImage, appliedBackground;

        void apply(ImageView next, int bg, int fg) {
            if (next != view) {
                restore();
                view = next;
            }
            if (view == null) return;
            ColorStateList image = view.getImageTintList(), background = view.getBackgroundTintList();
            if (image != appliedImage || appliedImage == null || appliedImage.getDefaultColor() != fg) {
                if (appliedImage == null || image != appliedImage) previousImage = image;
                appliedImage = ColorStateList.valueOf(fg);
                view.setImageTintList(appliedImage);
            }
            if (background != appliedBackground || appliedBackground == null || appliedBackground.getDefaultColor() != bg) {
                if (appliedBackground == null || background != appliedBackground) previousBackground = background;
                appliedBackground = ColorStateList.valueOf(bg);
                view.setBackgroundTintList(appliedBackground);
            }
        }

        void restore() {
            if (view != null) {
                if (view.getImageTintList() == appliedImage) view.setImageTintList(previousImage);
                if (view.getBackgroundTintList() == appliedBackground) view.setBackgroundTintList(previousBackground);
            }
            view = null;
            appliedImage = appliedBackground = previousImage = previousBackground = null;
        }
    }
}
