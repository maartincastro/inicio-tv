package dev.mrtin.inicio;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;

import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// The home screen. The page is designed at 1920 x 1080 (px() scales it to the TV's real size):
//  - top left, the date and a big clock, which glitch now and then while the remote rests;
//  - under the clock, the TV's inputs as circles on a neon cable that ends in the memory gauge;
//  - then the apps as neon cards, six to a row, down to the bottom margin;
//  - top right, small icons: every other app, Settings, picture, sleep timer, network, </>.
// Behind it all, a soft light in the focused card's colour turns slowly while the remote rests.
// Nothing redraws continuously: cards are drawn once into bitmaps, focus only scales and fades.
public class Home extends Activity {
    // Layout, at 1920 x 1080.
    private static final int MARGIN = 96, CARD_GAP = 40, BLOCK_TOP = 400, BOTTOM = 96, PER_ROW = 6, MAX_APPS = 12;
    private static final int CIRCLE = 150, CIRCLE_GAP = 24;
    private static final int CLOCK_TOP = 36, TIME_SIZE = 240, DATE_SIZE = 46;
    private static final int ICON_TOP = 38, ICON_BUTTON = 72, ICON_SIZE = 40, ICON_GAP = 12;
    // The light behind the page: crossfades in AMBIENT_MS, turns once a minute in steps of 80 ms
    // (smooth enough at that speed) after the remote has rested SPIN_REST.
    private static final int AMBIENT_MS = 450, TURN_MS = 60000, TURN_STEP = 80, SPIN_REST = 1500;
    private static final long GLITCH_MIN = 8000, GLITCH_MAX = 16000; // resting between glitches (#2)
    // With each glitch, the lit neon cuts out like a failing tube: its brightness at these times (ms).
    private static final int[] FLICKER_MS = {0, 25, 55, 85, 120, 150, 200, 260};
    private static final float[] FLICKER = {1f, 0.1f, 0.75f, 0.15f, 0.9f, 0.35f, 1f, 1f};

    // Tile keys besides apps (package names) and inputs (their ids).
    private static final String MORE = "more", SETTINGS = "settings", PICTURE = "brightness", SLEEP = "sleep",
            NETWORK = "network", DEV = "dev", RAM = "ram";
    private static final List<String> ICON_KEYS = Arrays.asList(MORE, SETTINGS, PICTURE, SLEEP, NETWORK, DEV);
    // On the home screen first, in this order; the rest of apps.txt follows.
    private static final List<String> FAVOURITES = Arrays.asList("com.google.android.youtube.tv",
            "com.netflix.ninja", "com.rblive.app", "com.spotify.tv.android");
    private static final String START = "com.netflix.ninja"; // focused when the TV turns on
    private static final String PLAY_STORE = "com.android.vending";
    // Not apps to open from "Apps": home screens, the TV's settings and its own TV player.
    private static final List<String> NOT_APPS = Arrays.asList("com.android.tv.settings", "com.android.tv",
            "com.google.android.tvlauncher", "com.google.android.leanbacklauncher", "com.mitv.tvhome.atv");
    private static final Map<String, String> NAMES = new HashMap<>(); // where the app's own name isn't what it is
    static { NAMES.put("com.rblive.app", "Movistar+"); }
    private static final List<String> KEEP_RUNNING = Arrays.asList("octohide.vpn"); // the VPN stays connected

    private float scale;
    private SharedPreferences prefs;
    private Neon neon;
    private Menus menus;
    private Inputs inputs;
    private Tv tv;

    private FrameLayout page;      // fixed to the screen
    private FrameLayout light;     // the turning light under the page, a square as wide as the diagonal
    private View lightLayer;
    private LinearLayout clock;
    private Glitch glitch;
    private NeonCable cable;
    private RamGauge ram;
    private final List<Tile> tiles = new ArrayList<>();
    private final List<View> placed = new ArrayList<>(); // everything buildTiles added, to take away
    private final List<String> onHome = new ArrayList<>(); // apps on the page, in order
    private final List<String> chosen = new ArrayList<>(); // apps.txt that are installed, in order
    private final Map<String, Integer> inputColours = new HashMap<>();
    private ImageView netIcon, sleepIcon, devIcon;

    private String focused, lastOpened, okDown;
    private boolean held, dirty = true, resting, devRinged;
    private int netState = -1;
    private long lastKey, lastStep, idle, nextGlitch = nextGlitch();
    private float angle;
    private int lightTint = 0xFFFFFFFF;
    private String lightKey;
    private Object lightRun, flickerRun;
    private final List<View> flickering = new ArrayList<>();
    private Bitmap lightMask;

    private int px(float v) { return Math.round(v * scale); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        scale = getResources().getDisplayMetrics().widthPixels / 1920f;
        prefs = getSharedPreferences("inicio", 0);
        neon = new Neon(this, scale);
        menus = new Menus(this, scale);
        inputs = new Inputs(this, prefs);
        tv = new Tv(this, this::refreshDev);

        getWindow().setBackgroundDrawable(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0xFF161B22, 0xFF10141A})); // a flat slate, just darker at the bottom
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        int side = (int) Math.ceil(Math.hypot(w, h));
        light = new FrameLayout(this);
        lightLayer = new View(this) {
            @Override public boolean hasOverlappingRendering() { return false; } // alpha applied as drawn
        };
        lightLayer.setAlpha(0f);
        light.addView(lightLayer, new FrameLayout.LayoutParams(-1, -1));
        page = new FrameLayout(this);
        page.setClipChildren(false);
        buildClock();
        FrameLayout stage = new FrameLayout(this);
        stage.addView(light, at((w - side) / 2, (h - side) / 2, side, side));
        stage.addView(page, new FrameLayout.LayoutParams(-1, -1));
        setContentView(stage);

        tv.watch();
        registerReceiver(screenOn, new IntentFilter(Intent.ACTION_SCREEN_ON));
        IntentFilter apps = new IntentFilter();
        apps.addAction(Intent.ACTION_PACKAGE_ADDED);
        apps.addAction(Intent.ACTION_PACKAGE_REMOVED);
        apps.addAction(Intent.ACTION_PACKAGE_CHANGED);
        apps.addDataScheme("package");
        registerReceiver(appsChanged, apps);
        TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tim != null) tim.registerCallback(inputsChanged, new android.os.Handler());
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm != null) try { cm.registerDefaultNetworkCallback(networkChanged); } catch (Exception ignored) {}
    }

    // The date small, then the time big under it in Roboto Thin, with two digits for the hour so it
    // is always as wide and nothing beside it moves.
    private void buildClock() {
        clock = new LinearLayout(this);
        clock.setOrientation(LinearLayout.VERTICAL);
        TextClock date = textClock("EEEE, d 'de' MMMM", DATE_SIZE, 0xA6FFFFFF,
                Menus.font("/system/fonts/Roboto-Light.ttf", Typeface.create("sans-serif-light", Typeface.NORMAL)));
        clock.addView(date, new LinearLayout.LayoutParams(-2, -2));
        TextClock time = textClock("HH:mm", TIME_SIZE, 0xF2FFFFFF,
                Menus.font("/system/fonts/Roboto-Thin.ttf", Typeface.create("sans-serif-thin", Typeface.NORMAL)));
        time.setFontFeatureSettings("tnum");
        time.setIncludeFontPadding(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = px(-12); // the big digits pulled up under the date
        clock.addView(time, lp);
        page.addView(clock, at(px(MARGIN), px(CLOCK_TOP), -2, -2));
        glitch = new Glitch(this);
        page.addView(glitch, new FrameLayout.LayoutParams(-1, -1));
    }

    private TextClock textClock(String format, int size, int colour, Typeface face) {
        TextClock c = new TextClock(this);
        c.setFormat12Hour(format);
        c.setFormat24Hour(format);
        c.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        c.setTextColor(colour);
        c.setTypeface(face);
        return c;
    }

    @Override
    protected void onDestroy() {
        tv.unwatch();
        unregisterReceiver(screenOn);
        unregisterReceiver(appsChanged);
        TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tim != null) tim.unregisterCallback(inputsChanged);
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm != null) try { cm.unregisterNetworkCallback(networkChanged); } catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (dirty) build();
        refreshNetwork();
        tv.keepSettings();
        refreshDev();
        refreshSleep(); // a timer that ran out, or was set from the TV's own menu
        tv.home();
        if (getCurrentFocus() == null && !tiles.isEmpty()) tiles.get(0).face.requestFocus();
        // Music only plays while its app is open: back here it pauses, and so does any that starts
        // while the home screen shows (an app resuming its last song).
        pauseMusic();
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audio != null) audio.registerAudioPlaybackCallback(musicStarted, null);
        resting = true;
        lastStep = SystemClock.uptimeMillis();
        light.removeCallbacks(turn);
        light.postDelayed(turn, TURN_STEP);
        if (ram != null) ram.start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resting = false;
        light.removeCallbacks(turn);
        glitch.cancel();
        stopFlicker();
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audio != null) audio.unregisterAudioPlaybackCallback(musicStarted);
        if (ram != null) ram.stop();
    }

    // Home pressed here or in an app: back to the last app or input opened from here.
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        Tile t = tile(lastOpened);
        if (t != null && intent != null && intent.hasCategory(Intent.CATEGORY_HOME)) t.face.requestFocus();
    }

    // After a menu or a window on top (the uninstall prompt): catch up on apps that changed.
    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) rebuildIfNeeded();
        else okDown = null; // an OK still held finishes in the window that took over
    }

    @Override
    public void onBackPressed() { /* the home screen: nothing to go back to */ }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        lastKey = SystemClock.uptimeMillis();
        glitch.cancel();
        stopFlicker();
        return super.dispatchKeyEvent(e);
    }

    // The TV turning on (it wakes from standby, it never fully powers off) starts on Netflix.
    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { focusStart(); }
    };

    private final BroadcastReceiver appsChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            dirty = true;
            rebuildIfNeeded();
        }
    };

    // The TV registers its inputs a while after starting (so a page built before had no circles,
    // #6) and sends bursts of changes: look half a second after the last one, and rebuild only when
    // the circles would change (a cable plugged in or out leaves them as they are).
    private String shownInputs = "";
    private final Runnable checkInputs = () -> {
        if (inputsKey().equals(shownInputs)) return;
        dirty = true;
        rebuildIfNeeded();
    };
    private final TvInputManager.TvInputCallback inputsChanged = new TvInputManager.TvInputCallback() {
        private void changed() {
            page.removeCallbacks(checkInputs);
            page.postDelayed(checkInputs, 500);
        }
        @Override public void onInputAdded(String id) { changed(); }
        @Override public void onInputRemoved(String id) { changed(); }
        @Override public void onInputUpdated(String id) { changed(); }
        @Override public void onInputStateChanged(String id, int state) { changed(); }
    };

    private String inputsKey() {
        StringBuilder b = new StringBuilder();
        for (TvInputInfo in : inputs.shown()) b.append(in.getId()).append('=').append(inputs.label(in)).append('\n');
        return b.toString();
    }

    private final ConnectivityManager.NetworkCallback networkChanged = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { runOnUiThread(Home.this::refreshNetwork); }
        @Override public void onLost(Network n) { runOnUiThread(Home.this::refreshNetwork); }
        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) { runOnUiThread(Home.this::refreshNetwork); }
    };

    // Only while the home screen is in front with no menu open; otherwise when it's back.
    private void rebuildIfNeeded() {
        if (dirty && hasWindowFocus()) build();
    }

    // ---- The page ----

    private void build() {
        dirty = false;
        // Removing the focused tile would hand focus along (and change `focused`): hold it off.
        String want = focused;
        int wantAt = onHome.indexOf(want);
        page.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        for (View v : placed) page.removeView(v);
        placed.clear();
        tiles.clear();
        inputColours.clear();
        onHome.clear();
        if (ram != null) ram.stop();

        PackageManager pm = getPackageManager();
        chosen.clear();
        for (String pkg : AppList.LIST) if (!chosen.contains(pkg) && launchIntent(pkg) != null) chosen.add(pkg);
        for (String pkg : FAVOURITES) if (chosen.contains(pkg)) onHome.add(pkg);
        for (String pkg : chosen) if (!onHome.contains(pkg) && onHome.size() < MAX_APPS) onHome.add(pkg);

        // One grid from margin to margin, six across, its rows sharing the height down to the bottom
        // margin: a row's worth for the inputs, then the apps.
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        int m = px(MARGIN), g = px(CARD_GAP);
        int cardW = (w - 2 * m - (PER_ROW - 1) * g) / PER_ROW;
        int rows = 1 + Math.max(1, (onHome.size() + PER_ROW - 1) / PER_ROW);
        int cardH = (h - px(BOTTOM) - px(BLOCK_TOP) - (rows - 1) * g) / rows;
        int appsTop = px(BLOCK_TOP) + cardH + g;

        // The inputs: circles over the left half of the row, just above the apps, then the gauge.
        List<TvInputInfo> shown = inputs.shown();
        shownInputs = inputsKey();
        int span = (w - 2 * m) / 2, count = shown.size() + 1;
        int d = Math.min(px(CIRCLE), (span - (count - 1) * px(CIRCLE_GAP)) / count);
        int cy = appsTop - g - d / 2, step = shown.isEmpty() ? 0 : (span - d) / shown.size();
        if (!shown.isEmpty()) {
            cable = new NeonCable(this, Math.max(2, px(3)));
            place(cable, m + d / 2, cy - px(20), shown.size() * step, px(40)); // from the first circle to the gauge
        } else cable = null;
        List<Tile> circles = new ArrayList<>();
        for (int i = 0; i < shown.size(); i++) {
            TvInputInfo in = shown.get(i);
            inputColours.put(in.getId(), inputs.colour(in));
            circles.add(addCard(in.getId(), inputs.symbol(in), m + i * step, cy - d / 2, d, d));
        }
        // The memory gauge, the last circle on the cable. OK on it frees memory.
        ram = new RamGauge(this, px(4), Menus.regular());
        place(ram, m + shown.size() * step, cy - d / 2, d, d);
        ram.setColour(lightTint);
        if (resting) ram.start();
        Tile gauge = new Tile(RAM, ram, scale);
        ram.setOnClickListener(v -> freeMemory());
        ram.setOnFocusChangeListener((v, has) -> {
            if (has) {
                focused = RAM;
                ambient(RAM);
                if (cable != null) cable.light(ram.statusColour());
            }
            gauge.focus(has);
        });
        tiles.add(gauge);
        circles.add(gauge);

        List<Tile> firstRow = new ArrayList<>();
        for (int i = 0; i < onHome.size(); i++) {
            String pkg = onHome.get(i);
            Tile t = addCard(pkg, neon.symbolOf(pkg), m + (i % PER_ROW) * (cardW + g), appsTop + (i / PER_ROW) * (cardH + g), cardW, cardH);
            if (i < PER_ROW) firstRow.add(t);
        }
        // Up from the first row goes to the nearest circle and down from a circle to the nearest app,
        // rather than wherever Android's own search lands.
        for (Tile a : firstRow) a.face.setNextFocusUpId(nearest(a, circles));
        for (Tile c : circles) c.face.setNextFocusDownId(nearest(c, firstRow));

        // The icons at the top right, level with the date; the last one's right edge lines up with
        // the apps' (its focus circle sticks out past them).
        List<String> icons = new ArrayList<>(ICON_KEYS);
        if (!chosen.contains(PLAY_STORE) && launchIntent(PLAY_STORE) != null) icons.add(0, PLAY_STORE);
        int ib = px(ICON_BUTTON), ig = px(ICON_GAP);
        int x = w - m + (ib - px(ICON_SIZE)) / 2 - icons.size() * ib - (icons.size() - 1) * ig;
        for (String key : icons) {
            addIcon(key, iconFor(key), x);
            x += ib + ig;
        }
        netIcon = tile(NETWORK).icon();
        sleepIcon = tile(SLEEP).icon();
        devIcon = tile(DEV).icon();
        netState = -1;
        devRinged = false;
        refreshNetwork();
        refreshSleep();
        refreshDev();

        page.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        // An app that went away hands focus to the one now in its place.
        if (wantAt >= 0 && !onHome.contains(want) && !onHome.isEmpty()) want = onHome.get(Math.min(wantAt, onHome.size() - 1));
        Tile again = tile(want);
        if (again != null) again.face.requestFocus();
        else focusStart();
    }

    private Drawable iconFor(String key) {
        switch (key) {
            case MORE: return new Icons(Icons.APPS);
            case SETTINGS: return new Icons(Icons.SETTINGS);
            case PICTURE: return new Icons(Icons.SUN);
            case SLEEP: return new Icons(Icons.MOON);
            case DEV: return new Icons(Icons.CODE);
            case NETWORK: return null; // set by refreshNetwork
            default: return neon.symbolOf(key);
        }
    }

    private void place(View v, int x, int y, int w, int h) {
        page.addView(v, at(x, y, w, h));
        placed.add(v);
    }

    private static FrameLayout.LayoutParams at(int x, int y, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.leftMargin = x;
        lp.topMargin = y;
        return lp;
    }

    private Tile addCard(final String key, Drawable symbol, int x, int y, int w, int h) {
        Integer c = colourOf(key);
        final Tile t = new Tile(this, neon, key, symbol, 0xFF000000 | (c == null ? Neon.NO_COLOUR : c), w, h, scale);
        t.face.setContentDescription(nameOf(key));
        t.face.setOnFocusChangeListener((v, has) -> {
            if (has) {
                focused = key;
                ambient(key);
                if (cable != null) cable.light(null); // the cable only lights up for the gauge
            }
            t.focus(has);
        });
        t.face.setOnClickListener(v -> open(key));
        final Runnable menu = Inputs.isInput(key) ? () -> inputMenu(key) : () -> appMenu(key);
        t.face.setOnKeyListener((v, code, ev) -> okOrMenu(key, menu, code, ev));
        place(t.box, x, y, w, h);
        tiles.add(t);
        return t;
    }

    private void addIcon(final String key, Drawable icon, int x) {
        int side = px(ICON_BUTTON);
        final Tile t = new Tile(this, key, icon, side, px(ICON_SIZE), scale);
        t.face.setContentDescription(nameOf(key));
        t.face.setOnFocusChangeListener((v, has) -> {
            if (has) {
                focused = key;
                ambient(null);
                if (cable != null) cable.light(null);
            }
            t.focus(has);
        });
        t.face.setOnClickListener(v -> open(key));
        place(t.box, x, px(ICON_TOP), side, side);
        tiles.add(t);
    }

    // OK opens on its key-up, and only if it went down on this same tile: an app that closes on OK's
    // key-down (Netflix's "Exit") hands the key-up to whatever is focused here. Holding OK, or Menu,
    // opens the tile's menu instead.
    private boolean okOrMenu(String key, Runnable menu, int code, KeyEvent ev) {
        boolean down = ev.getAction() == KeyEvent.ACTION_DOWN;
        if (code == KeyEvent.KEYCODE_MENU) {
            if (!down) menu.run();
            return true;
        }
        if (code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER && code != KeyEvent.KEYCODE_NUMPAD_ENTER)
            return false;
        if (down) {
            if (ev.getRepeatCount() == 0) {
                held = false;
                okDown = key;
            } else if (!held && ev.getEventTime() - ev.getDownTime() >= ViewConfiguration.getLongPressTimeout()) {
                held = true;
                menu.run();
            }
        } else {
            boolean mine = key.equals(okDown) && !ev.isCanceled();
            okDown = null;
            if (mine && !held) open(key);
        }
        return true;
    }

    // The tile in `to` whose middle is closest across to `from`'s.
    private static int nearest(Tile from, List<Tile> to) {
        Tile best = null;
        int x = middle(from), bestGap = Integer.MAX_VALUE;
        for (Tile t : to) {
            int gap = Math.abs(middle(t) - x);
            if (gap < bestGap) { best = t; bestGap = gap; }
        }
        if (best == null) return View.NO_ID;
        if (best.face.getId() == View.NO_ID) best.face.setId(View.generateViewId());
        return best.face.getId();
    }

    private static int middle(Tile t) {
        View placedView = t.box != null ? t.box : t.face;
        return ((FrameLayout.LayoutParams) placedView.getLayoutParams()).leftMargin + t.face.getLayoutParams().width / 2;
    }

    private Tile tile(String key) {
        if (key == null) return null;
        for (Tile t : tiles) if (t.key.equals(key)) return t;
        return null;
    }

    private void focusStart() {
        Tile t = tile(START);
        if (t == null && !onHome.isEmpty()) t = tile(onHome.get(0));
        if (t != null) t.face.requestFocus();
    }

    // A tile's colour (0xRRGGBB) for its outline and the light it casts, or null for none.
    private Integer colourOf(String key) {
        if (RAM.equals(key)) return ram == null ? null : ram.statusColour();
        if (inputColours.containsKey(key)) return inputColours.get(key);
        return Neon.colourOf(key);
    }

    private String nameOf(String key) {
        switch (key) {
            case MORE: return "Apps";
            case SETTINGS: return "Ajustes";
            case PICTURE: return "Imagen";
            case SLEEP: return "Temporizador";
            case NETWORK: return "Red";
            case DEV: return "Opciones para desarrolladores";
        }
        if (NAMES.containsKey(key)) return NAMES.get(key);
        if (Inputs.isInput(key)) {
            TvInputInfo in = inputs.byId(key);
            return in == null ? key : inputs.label(in);
        }
        try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(key, 0)).toString(); }
        catch (Exception e) { return key; }
    }

    private Intent launchIntent(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : pm.getLaunchIntentForPackage(pkg);
    }

    // ---- What each tile does ----

    private void open(String key) {
        if (!ICON_KEYS.contains(key) || NETWORK.equals(key) || DEV.equals(key)) lastOpened = key;
        if (Inputs.isInput(key)) {
            TvInputInfo in = inputs.byId(key);
            tv.inputOpened(in != null && inputs.console(in));
            inputs.open(key);
            return;
        }
        switch (key) {
            case MORE: showApps(); return;
            case SETTINGS: settingsMenu(); return;
            case PICTURE: openPicture(); return;
            case SLEEP: sleepMenu(); return;
            case NETWORK: start(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS); return;
            case DEV: devMenu(); return;
        }
        Intent i = launchIntent(key);
        if (i != null) try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
    }

    // The first of these settings screens that opens.
    private void start(String... actions) {
        for (String a : actions) {
            try {
                startActivity(new Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (Exception ignored) {}
        }
    }

    // This TV's own Picture menu, where Brightness is the backlight (#4); else its settings.
    private void openPicture() {
        Intent pic = new Intent().setClassName("com.android.tv.settings",
                "com.android.tv.settings.partnercustomizer.picture.PictureActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(pic); } catch (Exception e) { start(Settings.ACTION_SETTINGS); }
    }

    private void settingsMenu() {
        final boolean hidden = !inputs.hidden().isEmpty();
        String[] rows = hidden ? new String[] {"Entradas ocultas", "Ajustes de la TV"} : new String[] {"Ajustes de la TV"};
        menus.dropdown(tile(SETTINGS).face, rows, which -> {
            if (hidden && which == 0) hiddenInputs();
            else start(Settings.ACTION_SETTINGS);
        });
    }

    // The inputs taken off the home screen; OK opens one, and it stays hidden (#1).
    private void hiddenInputs() {
        final List<String> ids = new ArrayList<>();
        List<String> rows = new ArrayList<>();
        for (TvInputInfo in : inputs.all()) {
            if (!inputs.hidden().contains(in.getId())) continue;
            ids.add(in.getId());
            rows.add(inputs.label(in));
        }
        if (!ids.isEmpty()) menus.panel("Entradas ocultas", rows, which -> open(ids.get(which)));
    }

    // While a timer is set, the first row says how long is left.
    private void sleepMenu() {
        final List<String> rows = new ArrayList<>();
        final List<Integer> picks = new ArrayList<>();
        if (tv.sleepIndex() > 0) {
            rows.add("Se apaga en " + tv.sleepMinutesLeft() + " min");
            picks.add(-1);
        }
        for (int i : Tv.SLEEP_OFFERED) {
            rows.add(i == 0 ? "Sin temporizador" : Tv.SLEEP_MINUTES[i] + " min");
            picks.add(i);
        }
        menus.dropdown(tile(SLEEP).face, rows.toArray(new String[0]), which -> {
            if (picks.get(which) < 0) return;
            tv.setSleep(picks.get(which));
            refreshSleep();
        });
    }

    // </>: the developer options, or first what couldn't be put back, when there's something (#12).
    private void devMenu() {
        if (tv.problems.isEmpty()) {
            start(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            return;
        }
        final List<String> rows = new ArrayList<>(tv.problems);
        rows.add("Opciones para desarrolladores");
        menus.panel("Revisar", rows, which -> {
            if (which == rows.size() - 1) start(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        });
    }

    // Close ends the app's background processes (Home is in front, so it is in the background),
    // freeing its memory at once. Force stop and App info open Android's own page for it (a home
    // screen may not press those buttons itself); apps the TV came with can't be uninstalled.
    private void appMenu(final String pkg) {
        final boolean mine = userInstalled(pkg);
        menus.dropdown(tile(pkg).face, new String[] {"Cerrar app", "Forzar detención…", mine ? "Desinstalar" : "Info. de la app"},
                which -> {
                    Uri uri = Uri.parse("package:" + pkg);
                    if (which == 0) {
                        pauseMusic();
                        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                        if (am != null) am.killBackgroundProcesses(pkg);
                    } else {
                        Intent i = which == 2 && mine ? new Intent(Intent.ACTION_DELETE, uri)
                                : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri);
                        try { startActivity(i); } catch (Exception ignored) {}
                    }
                });
    }

    private boolean userInstalled(String pkg) {
        try { return (getPackageManager().getApplicationInfo(pkg, 0).flags & ApplicationInfo.FLAG_SYSTEM) == 0; }
        catch (PackageManager.NameNotFoundException e) { return false; }
    }

    // Name it after what's plugged in, or take it off the home screen (the TV itself keeps it).
    private void inputMenu(final String id) {
        menus.dropdown(tile(id).face, new String[] {"Renombrar", "Quitar del inicio"}, which -> {
            if (which == 0) renameInput(id);
            else {
                inputs.hide(id);
                focused = null;
                build();
            }
        });
    }

    // The TV's own name first (picking it drops ours), the usual boxes, then typing one.
    private void renameInput(final String id) {
        final TvInputInfo in = inputs.byId(id);
        if (in == null) return;
        final String own = inputs.tvLabel(in);
        final List<String> rows = new ArrayList<>();
        rows.add(own);
        for (String p : Inputs.PRESETS) if (!p.equals(own)) rows.add(p);
        rows.add("Escribe un nombre…");
        menus.panel("Renombrar", rows, which -> {
            if (which == rows.size() - 1) {
                menus.askText("Renombrar", inputs.label(in), text -> renamed(id, text));
                return;
            }
            renamed(id, which == 0 ? null : rows.get(which));
        });
    }

    private void renamed(String id, String name) {
        inputs.rename(id, name);
        focused = id;
        build();
    }

    // Every app that isn't on the home screen, by name: the rest of apps.txt and every other app
    // this TV can open. OK opens it (#3).
    private void showApps() {
        PackageManager pm = getPackageManager();
        TreeMap<String, String> byName = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String pkg : chosen) if (!onHome.contains(pkg)) byName.put(nameOf(pkg), pkg);
        for (String category : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0)) {
                String pkg = ri.activityInfo.packageName;
                if (onHome.contains(pkg) || byName.containsValue(pkg) || NOT_APPS.contains(pkg) || pkg.equals(getPackageName())) continue;
                String name = nameOf(pkg);
                if (!byName.containsKey(name)) byName.put(name, pkg);
            }
        }
        final List<String> pkgs = new ArrayList<>(byName.values());
        if (pkgs.isEmpty()) {
            menus.panel("Todas las apps ya están aquí", java.util.Collections.singletonList("OK"), which -> {});
            return;
        }
        final int size = px(48);
        menus.panel("Apps", new ArrayList<>(byName.keySet()), which -> icon(pm.getApplicationIcon(pkgs.get(which)), size),
                size, which -> open(pkgs.get(which)));
    }

    // An icon drawn small, to save memory: some apps ship huge ones.
    private Drawable icon(Drawable d, int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, size, size);
        d.draw(new Canvas(b));
        return new BitmapDrawable(getResources(), b);
    }

    // ---- Icons that show a state ----

    // Wi-Fi with its bars bright over the whole fan dimmed, a cable socket, or a slash for none.
    private void refreshNetwork() {
        if (netIcon == null) return;
        int state = networkState();
        if (state == netState) return;
        netState = state;
        if (state == 4) netIcon.setImageDrawable(new Icons(Icons.ETHERNET));
        else {
            Icons fan = new Icons(Icons.wifi(3));
            fan.setAlpha(0x47);
            netIcon.setImageDrawable(new LayerDrawable(new Drawable[] {fan,
                    new Icons(state == 0 ? Icons.OFFLINE : Icons.wifi(state))}));
        }
        ((View) netIcon.getParent()).setContentDescription(state == 0 ? "Sin conexión" : state == 4 ? "Ethernet" : "Wi-Fi");
    }

    // 0 offline, 1 to 3 Wi-Fi bars, 4 a cable.
    private int networkState() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkCapabilities c = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (c == null) return 0;
            if (!c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return 4;
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            return 1 + WifiManager.calculateSignalLevel(wm.getConnectionInfo().getRssi(), 3);
        } catch (Exception e) {
            return 0;
        }
    }

    // The moon in amber while a sleep timer is set.
    private void refreshSleep() {
        if (sleepIcon == null) return;
        if (tv.sleepIndex() > 0) sleepIcon.setColorFilter(0xFFFFC14D, PorterDuff.Mode.SRC_IN);
        else sleepIcon.clearColorFilter();
    }

    // </> in red while USB debugging is on (anyone at home could ask to control the TV), and inside
    // a ring while a setting couldn't be put back (#12).
    private void refreshDev() {
        if (devIcon == null) return;
        boolean ring = !tv.problems.isEmpty();
        if (ring != devRinged) {
            devRinged = ring;
            devIcon.setImageDrawable(new Icons(ring ? Icons.CODE_RINGED : Icons.CODE));
        }
        boolean adb = Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1;
        devIcon.setColorFilter(adb || ring ? 0xFFFF4D4D : 0x80FFFFFF, PorterDuff.Mode.SRC_IN);
    }

    // ---- Memory and music ----

    // Closes every app sitting in the background (only their processes: accounts and data stay),
    // except the VPN and the TV's own services, then shows on the gauge how much came back.
    private void freeMemory() {
        if (ram == null) return;
        pauseMusic();
        final long before = ram.available();
        ram.startFlush();
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        for (ApplicationInfo ai : getPackageManager().getInstalledApplications(0)) {
            boolean stock = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
            if ((stock && !chosen.contains(ai.packageName)) || KEEP_RUNNING.contains(ai.packageName)
                    || ai.packageName.equals(getPackageName())) continue;
            am.killBackgroundProcesses(ai.packageName);
        }
        // Android takes a moment to hand the memory back; the flush plays meanwhile.
        ram.postDelayed(() -> {
            long freed = Math.max(0, ram.available() - before) / (1024 * 1024);
            ram.endFlush(freed > 0 ? "-" + freed + " MB" : "OK");
            if (ram.hasFocus()) {
                lightKey = null;
                ambient(RAM);
                if (cable != null) cable.light(ram.statusColour());
            }
        }, 1100);
    }

    // The pause key, as a remote sends it (Spotify plays from a service Android won't close).
    private void pauseMusic() {
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audio == null || !audio.isMusicActive()) return;
        long now = SystemClock.uptimeMillis();
        audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
        audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
    }

    private final Runnable pauseSoon = this::pauseMusic;
    private final AudioManager.AudioPlaybackCallback musicStarted = new AudioManager.AudioPlaybackCallback() {
        @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
            page.removeCallbacks(pauseSoon);
            page.postDelayed(pauseSoon, 300); // once the player has really started
        }
    };

    // ---- The light behind the page ----

    // Fades the light to the focused tile's colour, or out for none. One layer whose tint moves from
    // the colour shown to the new one: a single texture to blend, which this TV keeps up with.
    private void ambient(String key) {
        if (key != null && colourOf(key) == null) key = null;
        if (key == null ? lightKey == null : key.equals(lightKey)) return;
        lightKey = key;
        if (lightLayer.getBackground() == null) lightLayer.setBackground(lightGlow());
        final Drawable glow = lightLayer.getBackground();
        final int from = lightTint, to = key == null ? lightTint : 0xFF000000 | colourOf(key);
        final float a0 = lightLayer.getAlpha(), a1 = key == null ? 0f : 1f;
        final boolean fresh = a0 == 0f; // nothing showing yet: take the new colour and just fade in
        final long start = SystemClock.uptimeMillis();
        final DecelerateInterpolator ease = new DecelerateInterpolator(1.8f);
        final Object run = new Object();
        lightRun = run;
        lightLayer.postOnAnimation(new Runnable() {
            @Override public void run() {
                if (lightRun != run) return;
                float t = Math.min(1f, (SystemClock.uptimeMillis() - start) / (float) AMBIENT_MS), e = ease.getInterpolation(t);
                lightTint = fresh ? to : Neon.mix(from, to, e);
                glow.setTint(lightTint);
                if (ram != null) ram.setColour(lightTint);
                lightLayer.setAlpha(a0 + (a1 - a0) * e);
                if (t < 1f) lightLayer.postOnAnimation(this);
            }
        });
    }

    // The light from the top right and bottom left corners, in soft blobs that thin out towards the
    // middle, drawn once in white at a quarter of the size (a soft glow loses nothing) and tinted.
    private Drawable lightGlow() {
        if (lightMask == null) {
            int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
            float side = (float) Math.hypot(w, h), x0 = (side - w) / 2 / side, y0 = (side - h) / 2 / side;
            float fw = w / side, fh = h / side;
            float[][] blobs = {{0x47, x0 + fw, y0, 950}, {0x2E, x0 + fw * 0.72f, y0 + fh * 0.3f, 620},
                    {0x38, x0, y0 + fh, 900}, {0x24, x0 + fw * 0.3f, y0 + fh * 0.78f, 560}};
            int quarter = Math.max(1, Math.round(side / 4));
            lightMask = Bitmap.createBitmap(quarter, quarter, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(lightMask);
            c.scale(0.25f, 0.25f);
            for (float[] b : blobs) {
                GradientDrawable g = new GradientDrawable();
                g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
                int white = ((int) b[0] << 24) | 0xFFFFFF;
                g.setColors(new int[] {white, white & 0x00FFFFFF});
                g.setGradientCenter(b[1], b[2]);
                g.setGradientRadius(px(b[3]));
                g.setDither(true);
                g.setBounds(0, 0, Math.round(side), Math.round(side));
                g.draw(c);
            }
        }
        BitmapDrawable d = new BitmapDrawable(getResources(), lightMask);
        d.setFilterBitmap(true);
        d.setTintMode(PorterDuff.Mode.SRC_IN);
        d.setTint(0xFFFFFFFF);
        return d;
    }

    private static long nextGlitch() {
        return GLITCH_MIN + (long) (Math.random() * (GLITCH_MAX - GLITCH_MIN));
    }

    // Only time away from the remote counts: the light stands still while browsing. Now and then,
    // resting, the date and time glitch and the lit neon flickers.
    private final Runnable turn = new Runnable() {
        @Override public void run() {
            if (!resting) return;
            long now = SystemClock.uptimeMillis();
            if (now - lastKey > SPIN_REST) {
                angle = (angle + 360f * (now - lastStep) / TURN_MS) % 360;
                light.setRotation(angle);
                idle += now - lastStep;
                if (idle > nextGlitch) {
                    idle = 0;
                    nextGlitch = nextGlitch();
                    glitch.play(clock);
                    flicker();
                }
            }
            lastStep = now;
            light.postDelayed(this, TURN_STEP);
        }
    };

    // The focused card's lit face, glow and ring, the gauge and the lit cable dim and come back
    // together, eased between FLICKER's points; only their alpha changes.
    private void flicker() {
        stopFlicker();
        View f = getCurrentFocus();
        for (Tile t : tiles) if (t.face == f) flickering.addAll(Arrays.asList(t.lightParts()));
        final Object run = new Object();
        flickerRun = run;
        final long start = SystemClock.uptimeMillis();
        page.postOnAnimation(new Runnable() {
            @Override public void run() {
                if (flickerRun != run) return;
                long t = SystemClock.uptimeMillis() - start;
                float k = 1f;
                for (int i = 1; i < FLICKER_MS.length; i++) {
                    if (t > FLICKER_MS[i]) continue;
                    float f = (t - FLICKER_MS[i - 1]) / (float) (FLICKER_MS[i] - FLICKER_MS[i - 1]);
                    f = f * f * (3 - 2 * f);
                    k = FLICKER[i - 1] + (FLICKER[i] - FLICKER[i - 1]) * f;
                    break;
                }
                for (View v : flickering) v.setAlpha(k);
                if (ram != null) ram.setLight(k);
                if (cable != null) cable.setFlicker(k);
                if (t < FLICKER_MS[FLICKER_MS.length - 1]) page.postOnAnimation(this);
                else stopFlicker();
            }
        });
    }

    private void stopFlicker() {
        flickerRun = null;
        for (View v : flickering) v.setAlpha(1f);
        flickering.clear();
        if (ram != null) ram.setLight(1f);
        if (cable != null) cable.setFlicker(1f);
    }

    // What ./tv test reads with `dumpsys activity top`: each tile (kind, key, position, size, whether
    // an app still opens, focus) and how many settings couldn't be put back. uiautomator can't be
    // used: the turning light means the screen is never idle.
    @Override
    public void dump(String prefix, FileDescriptor fd, PrintWriter out, String[] args) {
        super.dump(prefix, fd, out, args);
        for (Tile t : tiles) {
            View box = t.box != null ? t.box : t.face;
            String kind = RAM.equals(t.key) ? "ram" : Inputs.isInput(t.key) ? "entrada" : onHome.contains(t.key) ? "app" : "icono";
            String opens = "app".equals(kind) ? (launchIntent(t.key) != null ? " abre" : " no-abre") : "";
            out.println(prefix + "inicio-tile " + kind + " " + t.key + " " + box.getLeft() + "," + box.getTop() + " "
                    + t.face.getWidth() + "x" + t.face.getHeight() + opens + (t.face.hasFocus() ? " foco" : ""));
        }
        out.println(prefix + "inicio-problemas " + tv.problems.size());
    }
}
