package alastor.monet;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** A view skin: never replaces the launcher's mod data or listeners. */
public final class MonetMenu {
    private static final String TAG="MonetMenu", PACKAGE="org.levimc.launcher";
    private static final String CURRENT = "1.7.0";
    private static Menu17 modern;
    private static Utilities utilities;
    private static final String PREFIX=PACKAGE+".core.mods.inbuilt.overlay.";
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final WeakHashMap<View, Meta> META=new WeakHashMap<>();
    private static final Map<Integer,String> NAMES=new HashMap<>();
    private static Method getManager;
    private static Field managerActivity, managerMenu, menuRoot, managerButton, buttonRoot;
    private static Field menuSection, menuFilter;
    private static Object currentMenu;
    private static Activity activity;
    private static View root, fab;
    private static Drawable oldFabBackground;
    private static ColorStateList oldFabTint;
    private static SharedPreferences preferences;
    private static Theme theme;
    private static boolean running, styling;
    private static long nextPaletteCheck;
    private static int themeRevision, fabId;
    private static String section="MODULES", filter="ALL";
    private static LinearLayout themePanel;

    private MonetMenu() {}
    static Utilities utilities() { return utilities; }
    private static Field field(Class<?> c,String name) throws Exception {
        Field f=c.getDeclaredField(name); f.setAccessible(true); return f;
    }
    public static boolean initialize() {
        try {
            Class<?> manager=Class.forName(PREFIX+"InbuiltOverlayManager");
            Class<?> menu=Class.forName(PREFIX+"ModMenuOverlay");
            Class<?> button=Class.forName(PREFIX+"ModMenuButton");
            getManager=manager.getMethod("getInstance");
            managerActivity=field(manager,"activity"); managerMenu=field(manager,"modMenuOverlay");
            managerButton=field(manager,"modMenuButton"); buttonRoot=field(button,"buttonView");
            menuRoot=field(menu,"overlayView"); menuSection=field(menu,"activeSection");
            menuFilter=field(menu,"activeFilter");
            Log.i(TAG,"LeviLauncher/Pocket Cosmos menu bridge initialized");
            return true;
        } catch(Exception e) { Log.e(TAG,"Unsupported menu structure; original menu left intact",e); return false; }
    }
    public static void start() {
        UI.post(() -> { if(running)return; running=true; UI.post(PULSE); });
    }
    public static void stop() { UI.post(MonetMenu::stopOnUi); }
    private static void stopOnUi() {
        running=false; UI.removeCallbacks(PULSE);
        detachRoot();
        // hide() discards the styled view; the next open inflates the original XML.
        try { if(currentMenu!=null)currentMenu.getClass().getMethod("hide").invoke(currentMenu); }
        catch(Exception e){Log.w(TAG,"Could not close menu during disable",e);}
        releaseActivity();
        META.clear(); NAMES.clear();
    }
    static void fail(Exception e) {
        Log.e(TAG,"Skin disabled; original menu remains available",e);
        Activity a=activity; stopOnUi();
        if(a!=null&&!a.isFinishing())Toast.makeText(a,"Monet Menu could not theme this menu. Check the launch log.",Toast.LENGTH_LONG).show();
    }
    private static final Runnable PULSE=new Runnable() {
        @Override public void run() {
            if(!running)return;
            try {
                Object manager=getManager.invoke(null);
                if(manager!=null) {
                    Activity next=(Activity)managerActivity.get(manager);
                    if(next!=null&&!next.isDestroyed()&&!next.isFinishing()) {
                        if(activity!=next) {
                            releaseActivity();
                            activity=next;
                            String version=activity.getPackageManager().getPackageInfo(PACKAGE,0).versionName;
                            if(version != null && version.startsWith("v")) version=version.substring(1);
                            boolean current=CURRENT.equals(version);
                            if(!current && !"1.6.1".equals(version) && !"1.6.1-1.1.2.1".equals(version)
                                    && !"1.6.0-1.1.2.1".equals(version)) {
                                Toast.makeText(activity,"Monet Menu: unsupported launcher version "+version,Toast.LENGTH_LONG).show();
                                Log.w(TAG,"Version guard: "+version); stopOnUi(); return;
                            }
                            preferences=activity.getSharedPreferences("alastor_monet_menu",0);
                            fabId=id("mod_menu_fab");
                            utilities=new Utilities(activity,preferences); utilities.applySaved();
                            if(current) modern=new Menu17(activity,preferences,menuRoot.getDeclaringClass());
                            Log.i(TAG,"Launcher version accepted: "+version);
                            nextPaletteCheck=0;
                        }
                        Object menu=managerMenu.get(manager);
                        View nextRoot=menu==null?null:(View)menuRoot.get(menu);
                        currentMenu=menu;
                        Object button=managerButton.get(manager);
                        View buttonView=button==null?null:(View)buttonRoot.get(button);
                        ImageView nextFab=buttonView==null?null:buttonView.findViewById(fabId);
                        if(modern!=null) modern.tick(menu,nextRoot,nextFab);
                        else styleLegacy(nextRoot,nextFab);
                    } else if(activity!=null) releaseActivity();
                } else if(activity!=null) releaseActivity();
            } catch(Exception e){fail(e);return;}
            if(running)UI.postDelayed(this,activity==null?500:100);
        }
    };
    private static void releaseActivity() {
        if(modern!=null) { modern.close(); modern=null; }
        if(utilities!=null) { utilities.release(); utilities=null; }
        detachRoot(); restoreFab(); NAMES.clear();
        currentMenu=null; activity=null; preferences=null; theme=null;
    }
    private static void styleLegacy(View nextRoot, ImageView nextFab) throws Exception {
        updateTheme();
        if(nextRoot!=root) {
            detachRoot(); root=nextRoot;
            if(root!=null) {
                installSettings();
                root.getViewTreeObserver().addOnPreDrawListener(PREDRAW);
                styleNow();
            }
        }
        if(fab!=nextFab) {
            restoreFab(); fab=nextFab;
            if(fab!=null){oldFabBackground=fab.getBackground();oldFabTint=nextFab.getImageTintList();}
        }
        if(fab!=null)styleFab();
    }
    private static void restoreFab() {
        if(fab!=null){fab.setBackground(oldFabBackground);((ImageView)fab).setImageTintList(oldFabTint);META.remove(fab);}
        fab=null; oldFabBackground=null; oldFabTint=null;
    }
    private static void detachRoot() {
        if(root!=null && root.getViewTreeObserver().isAlive())root.getViewTreeObserver().removeOnPreDrawListener(PREDRAW);
        root=null; themePanel=null; META.clear();
    }
    private static final ViewTreeObserver.OnPreDrawListener PREDRAW=() -> {
        if(running&&!styling)try{styleNow();}catch(Exception e){UI.post(()->fail(e));}
        return true;
    };
    private static void updateTheme() {
        long now=SystemClock.uptimeMillis();
        if(theme!=null && now<nextPaletteCheck)return;
        nextPaletteCheck=now+1500;
        Theme next=new Theme(activity,preferences);
        if(theme==null||!next.same(theme)) {
            theme=next;themeRevision++;
            if(root!=null)root.invalidate();
        }
    }
    private static void styleNow() throws Exception {
        if(root==null||theme==null)return;
        styling=true;
        try {
            section=String.valueOf(menuSection.get(currentMenu));
            filter=String.valueOf(menuFilter.get(currentMenu));
            visit(root);
            styleThemeChoices();
        } finally { styling=false; }
    }
    private static int id(String name){return activity.getResources().getIdentifier(name,"id",PACKAGE);}
    private static String name(View v) {
        int id=v.getId(); if(id==View.NO_ID||id==0)return "";
        String value=NAMES.get(id);
        if(value==null){try{value=v.getResources().getResourceEntryName(id);}catch(Exception e){value="";}NAMES.put(id,value);}
        return value;
    }
    private static float dp(float value){return value*activity.getResources().getDisplayMetrics().density;}
    private static Meta meta(View v){Meta m=META.get(v);if(m==null){m=new Meta();META.put(v,m);}return m;}
    private static boolean isCard(View v){return v.getClass().getName().equals("androidx.cardview.widget.CardView");}
    private static void visit(View v) throws Exception {
        if(v==themePanel)return;
        Meta m=meta(v); String n=name(v);
        if(n.equals("mod_menu_container"))card(v,theme.surface,28);
        else if(n.equals("mod_menu_sidebar"))background(v,theme.side,0,false);
        else if(n.equals("mod_menu_logo") && v instanceof ImageView)styleLogo((ImageView)v,m);
        else if(n.equals("search_container"))background(v,theme.high,28,false);
        else if(n.startsWith("filter_")&&!n.equals("filter_bar")) {
            boolean selected=n.substring(7).equalsIgnoreCase(filter);
            background(v,selected?theme.secondary:theme.high,18,true);
            if(v instanceof TextView)text((TextView)v,selected?theme.onSecondary:theme.muted);
        } else if(n.startsWith("nav_")) {
            boolean selected=(section.equals("SETTINGS")&&n.startsWith("nav_settings")) ||
                (section.equals("HUD_EDITOR")&&n.startsWith("nav_hud_editor")) ||
                ((section.equals("MODULES")||section.equals("CONFIG"))&&n.startsWith("nav_modules"));
            background(v,selected?theme.secondary:Color.TRANSPARENT,24,true);
            int c=selected?theme.onSecondary:theme.muted;
            if(v instanceof TextView){text((TextView)v,c);ColorStateList old=((TextView)v).getCompoundDrawableTintList();if(old==null||old.getDefaultColor()!=c)((TextView)v).setCompoundDrawableTintList(tint(c));}
            if(v instanceof ImageView)image((ImageView)v,c);
            if(v.getAlpha()!=1f)v.setAlpha(1f);
        } else if(isCard(v)) {
            TextView status=v.findViewById(id("mod_card_status"));
            boolean on=status!=null&&isEnabledStatus(status);
            card(v,on?theme.secondary:theme.high,20);
        } else if(n.equals("mod_card_status")) {
            boolean on=isEnabledStatus((TextView)v);
            background(v,on?theme.primary:theme.high,16,true);
            text((TextView)v,on?theme.onPrimary:theme.muted);
        } else if(n.equals("mod_card_name"))text((TextView)v,theme.text);
        else if(n.equals("btn_close_menu")) {background(v,theme.high,24,true);image((ImageView)v,theme.muted);}
        else if(n.equals("compact_filter_selector")) {background(v,theme.secondary,20,true);text((TextView)v,theme.onSecondary);}
        else {
            tintKnownBackground(v,m);
            if(v instanceof TextView) {
                TextView tv=(TextView)v;
                int original=tv.getCurrentTextColor();
                if(original!=m.appliedText) m.textRole=textRole(original);
                if(m.textRole>0)text(tv,role(m.textRole));
                if(tv instanceof EditText) {
                    if(tv.getCurrentHintTextColor()!=theme.muted)tv.setHintTextColor(theme.muted);
                    if(Build.VERSION.SDK_INT>=29&&m.revision!=themeRevision){
                        GradientDrawable cursor=shape(theme.primary,1);cursor.setSize((int)dp(2),(int)dp(22));tv.setTextCursorDrawable(cursor);
                    }
                }
            }
            if(v instanceof ImageView&&!n.equals("mod_card_icon")) {
                ImageView iv=(ImageView)v; ColorStateList old=iv.getImageTintList();
                if(old!=null) {
                    int c=old.getDefaultColor();
                    if(c!=m.appliedImage)m.imageRole=(c==0xffffc107)?4:textRole(c);
                    if(m.imageRole>0)image(iv,role(m.imageRole));
                }
            }
        }
        if(v instanceof Switch)styleSwitch((Switch)v,m);
        else if(v instanceof CompoundButton && m.revision!=themeRevision) {
            ((CompoundButton)v).setButtonTintList(states(theme.primary,theme.muted));
        }
        if(v instanceof SeekBar && m.revision!=themeRevision) {
            SeekBar seek=(SeekBar)v;
            seek.setProgressTintList(tint(theme.primary));seek.setProgressBackgroundTintList(tint(theme.secondary));
            seek.setThumbTintList(tint(theme.primary));seek.setSplitTrack(false);
        }
        styleMaterialControl(v,m);
        m.revision=themeRevision;
        if(v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)visit(g.getChildAt(i));
        }
    }
    private static boolean isEnabledStatus(TextView tv) {
        int r=activity.getResources().getIdentifier("mod_status_enabled","string",PACKAGE);
        return r!=0&&tv.getText().toString().equals(activity.getString(r));
    }
    private static int textRole(int color) {
        if(color==0xff4ae0a0)return 3;
        if(color==0xfff1f4f6||color==0xffd6dce2||color==0xffffffff||color==0xffeeeeee)return 1;
        if(color==0xffa8b0b8||color==0xffb4bbc3||color==0xff888888||color==0xff8f979f||color==0xff555555||color==0xffaaaaaa)return 2;
        return 0;
    }
    private static int role(int role){return role==1?theme.text:role==2?theme.muted:role==4?theme.tertiary:theme.primary;}
    private static void text(TextView v,int color){Meta m=meta(v);m.appliedText=color;if(v.getCurrentTextColor()!=color)v.setTextColor(color);}
    private static ColorStateList tint(int c){return ColorStateList.valueOf(c);}
    private static void image(ImageView v,int c){Meta m=meta(v);m.appliedImage=c;ColorStateList old=v.getImageTintList();if(old==null||old.getDefaultColor()!=c)v.setImageTintList(tint(c));}
    private static int backgroundRole(int c) {
        if(c==0xff151719||c==0xff1c1f22)return 1;
        if(c==0xff202428||c==0xff24282c||c==0xff2a2a2a||c==0xff222222||c==0xff2a2f35)return 2;
        if(c==0xff27312e||c==0xff28302d||c==0x334ae0a0||c==0x284ae0a0||c==0x1a4ae0a0)return 3;
        if(c==0xff343a40||c==0xff333333)return 4;
        return 0;
    }
    private static Integer drawableColor(Drawable d) {
        if(d instanceof ColorDrawable)return ((ColorDrawable)d).getColor();
        if(d instanceof GradientDrawable){ColorStateList c=((GradientDrawable)d).getColor();return c==null?null:c.getDefaultColor();}
        return null;
    }
    private static void tintKnownBackground(View v,Meta m) {
        Drawable bg=v.getBackground();
        if(bg!=m.background) {Integer c=drawableColor(bg);m.backgroundRole=c==null?0:backgroundRole(c);}
        if(m.backgroundRole==0)return;
        int c=m.backgroundRole==1?theme.side:m.backgroundRole==2?theme.high:m.backgroundRole==3?theme.secondary:theme.outline;
        float radius=bg instanceof GradientDrawable?18:0;
        if(bg==m.background)radius=m.radius;
        background(v,c,radius,v.isClickable());
    }
    private static GradientDrawable shape(int color,float radius) {
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private static void background(View v,int c,float radius,boolean ripple) {
        Meta m=meta(v);
        if(v.getBackground()==m.background&&m.fill==c&&m.radius==radius&&m.ripple==ripple)return;
        Drawable d=shape(c,radius);
        if(ripple)d=new RippleDrawable(tint((theme.primary&0xffffff)|0x24000000),d,shape(Color.WHITE,radius));
        // setBackground can reset padding; preserve the host's original geometry.
        int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();
        v.setBackground(d);v.setPadding(l,t,r,b);
        m.background=d;m.fill=c;m.radius=radius;m.ripple=ripple;
    }
    private static void card(View v,int color,float radius) throws Exception {
        Meta m=meta(v);
        if(m.cardGet==null){Class<?> c=v.getClass();m.cardGet=c.getMethod("getCardBackgroundColor");m.cardSet=c.getMethod("setCardBackgroundColor",int.class);m.cardRadius=c.getMethod("setRadius",float.class);}
        ColorStateList current=(ColorStateList)m.cardGet.invoke(v);
        if(current.getDefaultColor()!=color)m.cardSet.invoke(v,color);
        if(m.cardRound!=radius){m.cardRadius.invoke(v,dp(radius));m.cardRound=radius;}
    }
    private static ColorStateList states(int checked,int unchecked) {
        return new ColorStateList(new int[][]{{-android.R.attr.state_enabled},{android.R.attr.state_checked},{}},new int[]{(unchecked&0xffffff)|0x61000000,checked,unchecked});
    }
    private static void styleSwitch(Switch sw,Meta m) {
        if(m.revision==themeRevision && sw.getThumbDrawable() instanceof SwitchPart)return;
        sw.setThumbTintList(null);sw.setTrackTintList(null);sw.setShowText(false);sw.setSplitTrack(false);
        sw.setSwitchMinWidth((int)dp(52));sw.setMinimumHeight((int)dp(48));
        sw.setTrackDrawable(new SwitchPart(false,theme));sw.setThumbDrawable(new SwitchPart(true,theme));
    }
    private static void styleMaterialControl(View v,Meta m) {
        if(m.revision==themeRevision)return;
        String c=v.getClass().getName();
        if(c.equals("com.google.android.material.slider.RangeSlider")||c.equals("com.google.android.material.slider.Slider")) {
            optional(v,"setTrackActiveTintList",ColorStateList.class,tint(theme.primary));
            optional(v,"setTrackInactiveTintList",ColorStateList.class,tint(theme.secondary));
            optional(v,"setThumbTintList",ColorStateList.class,tint(theme.primary));
        } else if(c.equals("com.google.android.material.chip.Chip")) {
            optional(v,"setChipBackgroundColor",ColorStateList.class,states(theme.secondary,theme.high));
            optional(v,"setChipStrokeColor",ColorStateList.class,tint(theme.outline));
            ((TextView)v).setTextColor(states(theme.onSecondary,theme.text));
        }
    }
    private static void optional(Object target,String name,Class<?> type,Object value) {
        try{target.getClass().getMethod(name,type).invoke(target,value);}catch(ReflectiveOperationException ignored){}
    }
    private static void styleFab(){background(fab,theme.secondary,16,true);image((ImageView)fab,theme.onSecondary);}
    private static void styleLogo(ImageView logo,Meta m) {
        // Use the same transparent leaf as the floating button. Tinting the
        // original adaptive launcher icon would also tint its opaque white tile.
        if(m.logoDrawable==null || logo.getDrawable()!=m.logoDrawable) {
            int leaf=activity.getResources().getIdentifier("ic_leaf_logo","drawable",PACKAGE);
            if(leaf==0)return; // Preserve the original logo if the asset is absent.
            Drawable glyph=activity.getResources().getDrawable(leaf,activity.getTheme());
            m.logoDrawable=LogoLayout.apply(logo,glyph);
        }
        background(logo,theme.secondary,12,false);
        image(logo,theme.onSecondary);
    }

    private static void installSettings() {
        View found=root.findViewById(id("settings_container"));
        if(!(found instanceof ScrollView))return;
        View child=((ScrollView)found).getChildAt(0);
        if(!(child instanceof LinearLayout))return;
        themePanel=new LinearLayout(activity);themePanel.setOrientation(LinearLayout.VERTICAL);themePanel.setPadding((int)dp(16),(int)dp(14),(int)dp(16),(int)dp(14));
        TextView title=label("Material You",16);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);themePanel.addView(title);
        TextView subtitle=label("Monet Menu · Monet Ate The Mod Menu",11);subtitle.setPadding(0,(int)dp(4),0,(int)dp(12));themePanel.addView(subtitle);
        LinearLayout choices=new LinearLayout(activity);
        String[] labels={"System","Light","Dark","AMOLED"};String[] values={"system","light","dark","amoled"};
        for(int i=0;i<labels.length;i++) {
            final String value=values[i];TextView button=label(labels[i],12);button.setTag(value);button.setGravity(Gravity.CENTER);button.setMinHeight((int)dp(48));button.setFocusable(true);button.setContentDescription(labels[i]+" menu theme");
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,(int)dp(48),1);lp.setMargins(0,0,(int)dp(4),0);choices.addView(button,lp);
            button.setOnClickListener(v->{preferences.edit().putString("mode",value).apply();refreshTheme();});
        }
        themePanel.addView(choices);
        Switch dynamic=new Switch(activity);dynamic.setText("Wallpaper colors");dynamic.setTextSize(13);dynamic.setChecked(preferences.getBoolean("dynamic",true));dynamic.setPadding(0,(int)dp(8),0,0);themePanel.addView(dynamic);
        dynamic.setOnCheckedChangeListener((b,on)->{preferences.edit().putBoolean("dynamic",on).apply();refreshTheme();});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=(int)dp(16);
        ((LinearLayout)child).addView(themePanel,0,lp);
        if(utilities!=null) {
            try {
                LinearLayout.LayoutParams up=new LinearLayout.LayoutParams(-1,-2);up.bottomMargin=(int)dp(16);
                ((LinearLayout)child).addView(utilities.panel(activity,theme.text,theme.muted,theme.primary),1,up);
            } catch(RuntimeException e){Log.w(TAG,"Utilities panel skipped",e);}
        }
    }
    private static TextView label(String label,int size){TextView v=new TextView(activity);v.setText(label);v.setTextSize(size);return v;}
    private static void refreshTheme(){nextPaletteCheck=0;updateTheme();if(root!=null)root.invalidate();}
    private static void styleThemeChoices() {
        if(themePanel==null)return;
        background(themePanel,theme.high,20,false);
        text((TextView)themePanel.getChildAt(0),theme.text);text((TextView)themePanel.getChildAt(1),theme.muted);
        ViewGroup choices=(ViewGroup)themePanel.getChildAt(2);
        String mode=preferences.getString("mode","system");
        for(int i=0;i<choices.getChildCount();i++) {
            TextView b=(TextView)choices.getChildAt(i);boolean selected=mode.equals(b.getTag());
            background(b,selected?theme.primary:theme.side,24,true);text(b,selected?theme.onPrimary:theme.text);b.setSelected(selected);
        }
        Switch sw=(Switch)themePanel.getChildAt(3);text(sw,theme.text);Meta m=meta(sw);styleSwitch(sw,m);m.revision=themeRevision;
    }
    private static final class Meta {
        int revision=-1,textRole,imageRole,appliedText,appliedImage,fill,backgroundRole;
        float radius,cardRound=-1;boolean ripple;Drawable background,logoDrawable;
        Method cardGet,cardSet,cardRadius;
    }
    static final class Theme {
        final int surface,side,high,primary,onPrimary,secondary,onSecondary,text,muted,outline,tertiary;
        Theme(Activity a,SharedPreferences prefs) {
            this(a, legacyDark(a,prefs), "amoled".equals(prefs.getString("mode","system")), prefs.getBoolean("dynamic",true));
        }
        private static boolean legacyDark(Activity a, SharedPreferences prefs) {
            String mode=prefs.getString("mode","system");
            return mode.equals("dark") || mode.equals("amoled") || (mode.equals("system") &&
                (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);
        }
        Theme(Activity a, boolean dark, boolean amoled, boolean wallpaper) {
            boolean dynamic=wallpaper && Build.VERSION.SDK_INT>=31;
            primary=systemColor(a,dynamic,"accent1",dark?200:600,dark?0xffd0bcff:0xff6750a4);
            onPrimary=Palette.readable(systemColor(a,dynamic,"accent1",dark?800:0,dark?0xff381e72:0xffffffff),primary);
            secondary=systemColor(a,dynamic,"accent2",dark?700:100,dark?0xff4a4458:0xffe8def8);
            onSecondary=Palette.readable(systemColor(a,dynamic,"accent2",dark?100:900,dark?0xffe8def8:0xff1d192b),secondary);
            surface=amoled?Color.BLACK:systemColor(a,dynamic,"neutral1",dark?900:10,dark?0xff141218:0xfffffbfe);
            side=amoled?0xff090909:Palette.mix(surface,primary,dark?0.04f:0.025f);
            high=amoled?0xff141414:Palette.mix(surface,primary,dark?0.11f:0.07f);
            text=Palette.readable(systemColor(a,dynamic,"neutral1",dark?100:900,dark?0xffe6e1e5:0xff1d1b20),high);
            muted=Palette.readable(systemColor(a,dynamic,"neutral2",dark?200:700,dark?0xffcac4d0:0xff49454f),high);
            outline=systemColor(a,dynamic,"neutral2",dark?600:400,0xff79747e);
            tertiary=systemColor(a,dynamic,"accent3",dark?200:600,dark?0xffefb8c8:0xff7d5260);
        }
        boolean same(Theme x){return surface==x.surface&&side==x.side&&high==x.high&&primary==x.primary&&onPrimary==x.onPrimary&&secondary==x.secondary&&onSecondary==x.onSecondary&&text==x.text&&muted==x.muted&&outline==x.outline&&tertiary==x.tertiary;}
        private static int systemColor(Activity a,boolean dynamic,String family,int tone,int fallback){
            if(!dynamic)return fallback;
            int id=a.getResources().getIdentifier("system_"+family+"_"+tone,"color","android");
            try{return id==0?fallback:a.getResources().getColor(id,a.getTheme());}catch(Resources.NotFoundException e){return fallback;}
        }
    }
    private static final class SwitchPart extends Drawable {
        final boolean thumb;final Theme colors;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final RectF rect=new RectF();
        final float density;
        SwitchPart(boolean thumb,Theme colors){this.thumb=thumb;this.colors=colors;this.density=activity.getResources().getDisplayMetrics().density;}
        private float px(float x){return x*density;}
        private boolean state(int wanted){for(int s:getState())if(s==wanted)return true;return false;}
        @Override public void draw(Canvas canvas){
            Rect b=getBounds();boolean checked=state(android.R.attr.state_checked);boolean enabled=state(android.R.attr.state_enabled);
            paint.setAlpha(enabled?255:100);paint.setStyle(Paint.Style.FILL);
            if(thumb){paint.setColor(checked?colors.onPrimary:colors.outline);paint.setAlpha(enabled?255:100);canvas.drawCircle(b.exactCenterX(),b.exactCenterY(),px(checked?12:8),paint);}
            else {rect.set(b);paint.setColor(checked?colors.primary:colors.high);paint.setAlpha(enabled?255:100);canvas.drawRoundRect(rect,px(16),px(16),paint);if(!checked){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(px(2));paint.setColor(colors.outline);paint.setAlpha(enabled?255:100);rect.inset(px(1),px(1));canvas.drawRoundRect(rect,px(15),px(15),paint);}}
        }
        @Override public boolean isStateful(){return true;}
        @Override protected boolean onStateChange(int[] states){invalidateSelf();return true;}
        @Override public int getIntrinsicWidth(){return (int)px(thumb?28:52);}
        @Override public int getIntrinsicHeight(){return (int)px(thumb?28:32);}
        @Override public boolean getPadding(Rect out){int p=(int)px(2);out.set(p,p,p,p);return true;}
        @Override public void setAlpha(int a){paint.setAlpha(a);invalidateSelf();}
        @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
