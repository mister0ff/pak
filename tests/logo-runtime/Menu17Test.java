package alastor.monet;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.os.Build;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.levimc.launcher.core.mods.inbuilt.overlay.HostFixture;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE, sdk={28,35})
public class Menu17Test {
    private static final int LOGO = 0x7f010001, PALETTE = 0x7f010002;
    public static class TestActivity extends Activity {
        Resources ids;
        @Override public Resources getResources() {
            Resources base=super.getResources();
            if (ids==null) ids = new Resources(base.getAssets(), base.getDisplayMetrics(), base.getConfiguration()) {
                @Override public int getIdentifier(String name, String type, String pkg) {
                    if ("org.levimc.launcher".equals(pkg) && "id".equals(type)) {
                        if ("mod_menu_logo".equals(name)) return LOGO;
                        if ("setting_menu_palette".equals(name)) return PALETTE;
                    }
                    return base.getIdentifier(name,type,pkg);
                }
            };
            return ids;
        }
    }
    private Activity activity;
    private SharedPreferences prefs, hostPrefs;
    private HostFixture menu;
    private Menu17 skin;
    private FrameLayout root;
    private LinearLayout page;
    private ImageView fab, logo;
    private int[] stockDark, stockLight, ocean;
    @Before public void setup() {
        activity = Robolectric.buildActivity(TestActivity.class).setup().get();
        hostPrefs = activity.getApplicationContext().getSharedPreferences("mod_menu_wind_appearance",0);
        hostPrefs.edit().clear().commit();
        prefs = activity.getSharedPreferences("alastor_monet_menu",0);
        prefs.edit().clear().putBoolean("dynamic",false).commit();
        menu = new HostFixture(activity);
        root = new FrameLayout(activity);
        fab = new ImageView(activity);
        createContent();
        stockDark = menu.colors(0,true);
        stockLight = menu.colors(0,false);
        ocean = menu.colors(2,true);
    }
    private void createContent() {
        root.removeAllViews();
        page = new LinearLayout(activity);
        root.addView(page);
        LinearLayout anchor = new LinearLayout(activity);
        anchor.setId(PALETTE);
        page.addView(anchor);
        logo = new ImageView(activity);
        logo.setId(LOGO);
        page.addView(logo);
    }
    private void tick() throws Exception { skin.tick(menu,root,fab); }
    private void enable() throws Exception {
        skin = new Menu17(activity,prefs,HostFixture.class);
        tick();
    }
    @After public void cleanup() { if (skin!=null) skin.close(); }
    @Test public void themeRowsAndIconsRestore() throws Exception {
        ColorStateList original = ColorStateList.valueOf(0xff772277);
        fab.setImageTintList(original);
        enable();
        assertEquals(1,menu.rebuilds);
        assertEquals(0xff141218,menu.colors(0,true)[0]);
        assertEquals(0xfffffbfe,menu.colors(0,false)[0]);
        assertArrayEquals(ocean,menu.colors(2,true));
        assertSame(logo.getImageTintList(),fab.getImageTintList());
        assertTrue(Palette.contrast(fab.getImageTintList().getDefaultColor(),fab.getBackgroundTintList().getDefaultColor())>=4.5);
        tick();
        assertEquals(1,menu.rebuilds);
        skin.close();
        skin=null;
        assertArrayEquals(stockDark,menu.colors(0,true));
        assertArrayEquals(stockLight,menu.colors(0,false));
        assertSame(original,fab.getImageTintList());
        assertNull(logo.getBackgroundTintList());
    }
    @Test public void preferencesSurviveContentReplacement() throws Exception {
        prefs.edit().putString("mode","amoled").commit();
        enable();
        assertEquals(1,hostPrefs.getInt("theme",-1));
        assertEquals(0xff000000,menu.colors(0,true)[0]);
        assertEquals(0xfffffbfe,menu.colors(0,false)[0]);
        LinearLayout group=(LinearLayout)page.getChildAt(0);
        Switch black=(Switch)group.getChildAt(group.getChildCount()-1);
        assertTrue(black.isChecked());
        black.setChecked(false);
        tick();
        assertEquals(0xff141218,menu.colors(0,true)[0]);
        assertEquals(2,menu.rebuilds);
        createContent();
        tick();
        LinearLayout newGroup=(LinearLayout)page.getChildAt(0);
        assertNotSame(group,newGroup);
        assertFalse(((Switch)newGroup.getChildAt(newGroup.getChildCount()-1)).isChecked());
        assertEquals(Build.VERSION.SDK_INT>=31?3:2,newGroup.getChildCount());
        tick();
        assertEquals(3,page.getChildCount());
    }
    @Test public void nativePresetAndColorModeSurviveUpgrade() throws Exception {
        prefs.edit().putString("mode","dark").commit();
        hostPrefs.edit().putInt("theme",2).putString("palette_id","ocean").commit();
        enable();
        assertEquals(2,hostPrefs.getInt("theme",-1));
        assertEquals(0,menu.rebuilds);
        LinearLayout controls=(LinearLayout)page.getChildAt(0);
        ((Button)controls.getChildAt(0)).performClick();
        assertEquals("graphite",hostPrefs.getString("palette_id",""));
        assertArrayEquals(ocean,menu.colors(2,true));
        assertEquals(1,menu.rebuilds);
    }
    @Test public void stockRetintAndWallpaperToggle() throws Exception {
        enable();
        int glyph=fab.getImageTintList().getDefaultColor();
        fab.setImageTintList(null);
        tick();
        assertEquals(glyph,fab.getImageTintList().getDefaultColor());
        if(Build.VERSION.SDK_INT>=31) {
            LinearLayout group=(LinearLayout)page.getChildAt(0);
            Switch wallpaper=(Switch)group.getChildAt(1);
            wallpaper.setChecked(true);
            tick();
            int system=activity.getResources().getIdentifier("system_accent1_200","color","android");
            assertNotEquals(0, system);
            assertEquals(activity.getColor(system),menu.colors(0,true)[7]);
            assertEquals(true,prefs.getBoolean("dynamic",false));
        }
    }
}
