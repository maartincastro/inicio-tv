package dev.mrtin.inicio;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

// The TV-side settings the home screen looks after. All of them need permissions ./tv grants once
// (WRITE_SECURE_SETTINGS, and WRITE_SETTINGS through appops); without them nothing changes.
//  - ajustes.txt (shared with ./tv): put back whenever the home screen starts or comes back, as a
//    restart or a Xiaomi update can reset them (#11). What can't be put back is kept in problems,
//    for the ring around </> (#12).
//  - Game mode, always on: the TV's hidden game mode takes the picture's delay from 85 to 34 ms.
//    The TV keeps it per input and resets it as one opens, so it's set again when an input is up;
//    consoles also get the Personalizado picture, where the motion chip is at its quickest (#5).
//  - The sleep timer: the TV's own, which only stores which of its choices is set (#13).
final class Tv {
    interface Listener { void problemsChanged(); }

    private static final String GAME_MODE = "tv_picture_video_game_mode";
    private static final String PICTURE_MODE = "picture_mode";
    private static final int PICTURE_CUSTOM = 0; // Personalizado
    private static final String EDID = "tv_input_hdmi_edid_version";
    private static final String SLEEP = "tv_timer_sleep_timer_entry_values";
    private static final String SLEEP_LEFT = "sleep_timer_remain_time"; // seconds
    // The TV's timer choices, by index; the home screen offers off, 30, 60, 90 and 120 minutes.
    static final int[] SLEEP_MINUTES = {0, 10, 20, 30, 40, 50, 60, 90, 120};
    static final int[] SLEEP_OFFERED = {0, 3, 6, 7, 8};

    private final Context context;
    private final ContentResolver cr;
    private final Handler handler = new Handler();
    private final Listener listener;
    final List<String> problems = new ArrayList<>();
    private ContentObserver watcher;
    private boolean consoleOnScreen;
    private long quietUntil; // our own writes to game mode, not the TV's
    private final Limit refixes = new Limit(), regames = new Limit();

    Tv(Context context, Listener listener) {
        this.context = context;
        this.cr = context.getContentResolver();
        this.listener = listener;
    }

    // At most five times a minute: if the TV keeps changing something back, stop fighting it.
    private static final class Limit {
        private long window;
        private int count;
        boolean allow() {
            long now = SystemClock.uptimeMillis();
            if (now - window > 60000) { window = now; count = 0; }
            return ++count <= 5;
        }
    }

    // Puts ajustes.txt back, writing only what differs: the EDID, for one, makes every HDMI device
    // renegotiate (the picture blinks).
    void keepSettings() {
        List<String> found = new ArrayList<>();
        if (context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED)
            found.add("Falta el permiso del modo juego (./tv restaurar)");
        if (!Settings.System.canWrite(context)) found.add("Falta el permiso para ajustes del sistema (./tv restaurar)");
        for (String[] s : TvSettingsList.LIST) {
            if (same(read(s[0], s[1]), s[2])) continue;
            try { write(s[0], s[1], s[2]); } catch (SecurityException ignored) {}
            if (!same(read(s[0], s[1]), s[2])) found.add(s[1] + " no se puede poner a " + s[2]);
        }
        if (found.equals(problems)) return;
        problems.clear();
        problems.addAll(found);
        listener.problemsChanged();
    }

    private static boolean same(String have, String want) {
        if (want.equals(have)) return true;
        try { return have != null && Float.parseFloat(have) == Float.parseFloat(want); } // 0 and 0.0
        catch (NumberFormatException e) { return false; }
    }

    private String read(String ns, String name) {
        if ("secure".equals(ns)) return Settings.Secure.getString(cr, name);
        if ("system".equals(ns)) return Settings.System.getString(cr, name);
        return Settings.Global.getString(cr, name);
    }

    private void write(String ns, String name, String value) {
        if ("secure".equals(ns)) Settings.Secure.putString(cr, name, value);
        else if ("system".equals(ns)) Settings.System.putString(cr, name, value);
        else Settings.Global.putString(cr, name, value);
    }

    // Watches the EDID (the TV can change it later on, #9) and game mode and the picture mode (the
    // TV turns game mode off when an input renegotiates, the PS5 switching HDR say), and puts them
    // back a moment later, once the TV has finished its own switching.
    void watch() {
        watcher = new ContentObserver(handler) {
            @Override public void onChange(boolean self, android.net.Uri uri) {
                if (uri != null && uri.equals(Settings.Global.getUriFor(EDID))) {
                    handler.removeCallbacks(refix);
                    handler.postDelayed(refix, 1500);
                } else if (SystemClock.uptimeMillis() >= quietUntil) {
                    handler.removeCallbacks(regame);
                    handler.postDelayed(regame, 1500);
                }
            }
        };
        for (String s : new String[] {EDID, GAME_MODE, PICTURE_MODE})
            cr.registerContentObserver(Settings.Global.getUriFor(s), false, watcher);
    }

    void unwatch() {
        if (watcher != null) cr.unregisterContentObserver(watcher);
        handler.removeCallbacksAndMessages(null);
    }

    private final Runnable refix = () -> { if (refixes.allow()) keepSettings(); };
    private final Runnable regame = () -> { if (regames.allow()) gameMode(consoleOnScreen, false); };

    // Back on the home screen: the apps share its game mode.
    void home() {
        consoleOnScreen = false;
        handler.removeCallbacks(regame);
        gameMode(false, false);
    }

    // An input was just opened: once it's up (the TV resets it as it opens), set game mode on it.
    void inputOpened(final boolean console) {
        consoleOnScreen = console;
        handler.removeCallbacks(regame);
        handler.postDelayed(() -> gameMode(console, true), 2500);
    }

    // force switches game mode off and on even when it reads on: only a change reaches the chip.
    private void gameMode(boolean console, boolean force) {
        try {
            if (console && Settings.Global.getInt(cr, PICTURE_MODE, PICTURE_CUSTOM) != PICTURE_CUSTOM)
                Settings.Global.putInt(cr, PICTURE_MODE, PICTURE_CUSTOM);
            int now = Settings.Global.getInt(cr, GAME_MODE, 0);
            if (now != 0 && !force) return;
            quietUntil = SystemClock.uptimeMillis() + 1500;
            if (now != 0) Settings.Global.putInt(cr, GAME_MODE, 0);
            handler.postDelayed(() -> {
                try { Settings.Global.putInt(cr, GAME_MODE, 1); } catch (SecurityException ignored) {}
            }, 400);
        } catch (SecurityException ignored) {}
    }

    // The timer choice set now (an index into SLEEP_MINUTES), 0 for none.
    int sleepIndex() {
        int i = Settings.Global.getInt(cr, SLEEP, 0);
        return i > 0 && i < SLEEP_MINUTES.length ? i : 0;
    }

    int sleepMinutesLeft() {
        return Math.max(1, (Settings.Global.getInt(cr, SLEEP_LEFT, 0) + 59) / 60);
    }

    void setSleep(int index) {
        try { Settings.Global.putInt(cr, SLEEP, index); } catch (SecurityException ignored) {}
    }
}
