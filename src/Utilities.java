package alastor.monet;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Painel "Utilidades" do Monet Menu. Usa só APIs públicas do Android e nunca
 * mexe nos dados ou listeners dos mods do launcher.
 *
 * Funções: informações na tela (hora, bateria, RAM livre), brilho
 * personalizado, manter a tela ligada, volume de mídia, copiar informações do
 * dispositivo e limpar o cache do app.
 */
final class Utilities {
    private static final String TAG = "MonetMenu";
    static final String K_HUD = "util_hud", K_AWAKE = "util_awake",
            K_BRIGHT_ON = "util_bright_on", K_BRIGHT = "util_bright";

    private final Activity activity;
    private final SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private TextView hud;
    private boolean released;

    Utilities(Activity activity, SharedPreferences prefs) {
        this.activity = activity;
        this.prefs = prefs;
    }

    /** Reaplica o que o jogador deixou ligado; chamado quando a Activity é adotada. */
    void applySaved() {
        try {
            setAwake(prefs.getBoolean(K_AWAKE, false));
            setBrightness(prefs.getBoolean(K_BRIGHT_ON, false), prefs.getInt(K_BRIGHT, 60));
            setHud(prefs.getBoolean(K_HUD, false));
        } catch (RuntimeException e) {
            Log.w(TAG, "Utilities: could not apply saved options", e);
        }
    }

    /** Desfaz tudo que foi aplicado na janela (mod desativado ou Activity trocada). */
    void release() {
        released = true;
        ui.removeCallbacksAndMessages(null);
        removeHud();
        try {
            Window w = activity.getWindow();
            w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            w.setAttributes(lp);
        } catch (RuntimeException e) {
            Log.w(TAG, "Utilities: could not restore window state", e);
        }
    }

    // ---------------------------------------------------------------- efeitos

    private void setAwake(boolean on) {
        Window w = activity.getWindow();
        if (on) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void setBrightness(boolean on, int percent) {
        Window w = activity.getWindow();
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.screenBrightness = on
                ? Math.max(0.02f, Math.min(1f, percent / 100f))
                : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        w.setAttributes(lp);
    }

    private void setHud(boolean on) {
        if (!on) { removeHud(); return; }
        if (hud != null || released) return;
        TextView v = new TextView(activity);
        v.setTextSize(11);
        v.setTextColor(Color.WHITE);
        v.setClickable(false);
        v.setFocusable(false);
        int h = dp(8), t = dp(4);
        v.setPadding(h, t, h, t);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x99000000);
        bg.setCornerRadius(dp(10));
        v.setBackground(bg);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        lp.setMargins(0, dp(6), dp(6), 0);
        activity.addContentView(v, lp);
        hud = v;
        ui.post(hudTick);
    }

    private void removeHud() {
        ui.removeCallbacks(hudTick);
        if (hud != null && hud.getParent() instanceof ViewGroup)
            ((ViewGroup) hud.getParent()).removeView(hud);
        hud = null;
    }

    private final Runnable hudTick = new Runnable() {
        @Override public void run() {
            if (hud == null || released) return;
            hud.setText(clock.format(new Date()) + " · " + battery() + " · " + freeRam());
            ui.postDelayed(this, 1000);
        }
    };

    private String battery() {
        Intent i = activity.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return "--%";
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        if (level < 0 || scale <= 0) return "--%";
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        return (level * 100 / scale) + "%" + (charging ? "⚡" : "");
    }

    private String freeRam() {
        ActivityManager am = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return "RAM --";
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return "RAM " + (mi.availMem / 1048576L) + " MB livres";
    }

    private String deviceInfo() {
        StringBuilder s = new StringBuilder();
        s.append("Dispositivo: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        s.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        s.append("ABI: ").append(Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "?").append('\n');
        ActivityManager am = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            s.append("RAM total: ").append(mi.totalMem / 1048576L).append(" MB\n");
        }
        try {
            s.append("Launcher: ").append(activity.getPackageName()).append(' ')
                    .append(activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName);
        } catch (Exception e) {
            s.append("Launcher: ").append(activity.getPackageName());
        }
        return s.toString();
    }

    private void copyInfo() {
        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText("Informações do dispositivo", deviceInfo()));
        Toast.makeText(activity, "Informações copiadas", Toast.LENGTH_SHORT).show();
    }

    private static long delete(File f, boolean keepRoot) {
        long freed = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) freed += delete(k, false);
        if (!keepRoot) {
            long len = f.isFile() ? f.length() : 0;
            if (f.delete()) freed += len;
        }
        return freed;
    }

    private void clearCache() {
        long freed = 0;
        try {
            freed += delete(activity.getCacheDir(), true);
            File ext = activity.getExternalCacheDir();
            if (ext != null) freed += delete(ext, true);
        } catch (RuntimeException e) {
            Log.w(TAG, "Utilities: cache clear failed", e);
        }
        Toast.makeText(activity, "Cache limpo: " + String.format(Locale.getDefault(), "%.1f", freed / 1048576.0) + " MB",
                Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ painel

    private int dp(float v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }

    /** Monta o painel com as cores do tema ativo; cada chamada cria uma view nova. */
    View panel(Context c, int fg, int muted, int accent) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(8), dp(8), dp(8), dp(8));

        TextView title = text(c, "Utilidades", 14, fg);
        box.addView(title);
        TextView hint = text(c, "Ferramentas rápidas para jogar", 11, muted);
        hint.setPadding(0, dp(2), 0, dp(6));
        box.addView(hint);

        box.addView(toggle(c, "Informações na tela (hora, bateria, RAM)", prefs.getBoolean(K_HUD, false), fg, accent, on -> {
            prefs.edit().putBoolean(K_HUD, on).apply();
            setHud(on);
        }));
        box.addView(toggle(c, "Manter a tela ligada", prefs.getBoolean(K_AWAKE, false), fg, accent, on -> {
            prefs.edit().putBoolean(K_AWAKE, on).apply();
            setAwake(on);
        }));

        final SeekBar bright = seek(c, 100, Math.max(1, prefs.getInt(K_BRIGHT, 60)), accent);
        bright.setEnabled(prefs.getBoolean(K_BRIGHT_ON, false));
        box.addView(toggle(c, "Brilho personalizado", prefs.getBoolean(K_BRIGHT_ON, false), fg, accent, on -> {
            prefs.edit().putBoolean(K_BRIGHT_ON, on).apply();
            bright.setEnabled(on);
            setBrightness(on, Math.max(1, bright.getProgress()));
        }));
        bright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (!user) return;
                int v = Math.max(1, p);
                prefs.edit().putInt(K_BRIGHT, v).apply();
                setBrightness(true, v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(bright);

        AudioManager audio = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        if (audio != null) {
            TextView vol = text(c, "Volume de mídia", 13, fg);
            vol.setPadding(0, dp(10), 0, 0);
            box.addView(vol);
            SeekBar volume = seek(c, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                    audio.getStreamVolume(AudioManager.STREAM_MUSIC), accent);
            volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                    if (user) audio.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0);
                }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            box.addView(volume);
        }

        LinearLayout actions = new LinearLayout(c);
        actions.setPadding(0, dp(10), 0, 0);
        actions.addView(button(c, "Copiar info do aparelho", fg, accent, this::copyInfo), weight());
        actions.addView(button(c, "Limpar cache", fg, accent, this::clearCache), weight());
        box.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    private static LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(0, 0, 8, 0);
        return lp;
    }

    private TextView text(Context c, String s, int size, int color) {
        TextView v = new TextView(c);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        return v;
    }

    private Switch toggle(Context c, String label, boolean checked, int fg, int accent, Consumer<Boolean> change) {
        Switch s = new Switch(c);
        s.setText(label);
        s.setTextColor(fg);
        s.setTextSize(13);
        s.setMinHeight(dp(44));
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[]{accent, fg}));
        s.setTrackTintList(new ColorStateList(states, new int[]{(accent & 0xffffff) | 0x80000000, (fg & 0xffffff) | 0x55000000}));
        s.setChecked(checked);
        s.setOnCheckedChangeListener((b, on) -> {
            try { change.accept(on); } catch (RuntimeException e) { Log.w(TAG, "Utilities toggle failed", e); }
        });
        return s;
    }

    private SeekBar seek(Context c, int max, int progress, int accent) {
        SeekBar s = new SeekBar(c);
        s.setMax(max);
        s.setProgress(Math.max(0, Math.min(max, progress)));
        s.setProgressTintList(ColorStateList.valueOf(accent));
        s.setThumbTintList(ColorStateList.valueOf(accent));
        s.setProgressBackgroundTintList(ColorStateList.valueOf((accent & 0xffffff) | 0x44000000));
        return s;
    }

    private TextView button(Context c, String label, int fg, int accent, Runnable action) {
        TextView b = text(c, label, 12, fg);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(44));
        b.setClickable(true);
        b.setFocusable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor((accent & 0xffffff) | 0x33000000);
        bg.setCornerRadius(dp(22));
        b.setBackground(bg);
        b.setOnClickListener(v -> {
            try { action.run(); } catch (RuntimeException e) { Log.w(TAG, "Utilities action failed", e); }
        });
        return b;
    }
}
