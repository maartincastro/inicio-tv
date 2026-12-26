package dev.mrtin.inicio;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

// The TV's own sockets as the home screen shows them: the antenna (as "TV"), HDMI and AV. Each can
// be given a name (what's plugged in: PS5, Wii…) and taken off the home screen, both saved on the TV.
// Until something is changed on the TV, the names and hidden inputs come from entradas.txt.
final class Inputs {
    static final int MAX = 4; // circles that fit by the clock
    private static final String NAMES = "inputnames", HIDDEN = "hiddeninputs";
    // Names an input can be given with the remote alone, no typing.
    static final String[] PRESETS = {"TV", "PS5", "PlayStation", "Xbox", "Switch", "Wii", "Portátil", "PC",
            "USB-C", "Blu-ray", "Barra de sonido"};

    enum Kind { PLAYSTATION, CONSOLE, WII, ANTENNA, USB, OTHER }

    private final Context context;
    private final SharedPreferences prefs;

    Inputs(Context context, SharedPreferences prefs) {
        this.context = context;
        this.prefs = prefs;
    }

    // Input ids have a slash (com.mediatek.tvinput/.hdmi.HDMIInputService/HW3); app keys don't.
    static boolean isInput(String key) { return key != null && key.indexOf('/') > 0; }

    // Every socket the TV reports and hasn't switched off itself: the antenna first (one, even when
    // the TV lists a tuner per standard), then HDMI, then the rest.
    List<TvInputInfo> all() {
        List<TvInputInfo> out = new ArrayList<>();
        TvInputManager tim = (TvInputManager) context.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim == null) return out;
        boolean tuner = false;
        List<TvInputInfo> list = new ArrayList<>(tim.getTvInputList());
        Collections.sort(list, (a, b) -> rank(a) != rank(b) ? rank(a) - rank(b) : a.getId().compareTo(b.getId()));
        for (TvInputInfo in : list) {
            boolean socket = in.isPassthroughInput() || in.getType() == TvInputInfo.TYPE_TUNER;
            if (!socket || in.getParentId() != null || in.isHidden(context)) continue;
            if (in.getType() == TvInputInfo.TYPE_TUNER) {
                if (tuner) continue;
                tuner = true;
            }
            out.add(in);
        }
        return out;
    }

    private static int rank(TvInputInfo in) {
        return in.getType() == TvInputInfo.TYPE_TUNER ? 0 : in.getType() == TvInputInfo.TYPE_HDMI ? 1 : 2;
    }

    // The ones on the home screen: consoles first (the PS5 before the Wii), then the antenna, then the
    // rest, cut at MAX after sorting so an unnamed HDMI is what's left out, never a console (#1).
    List<TvInputInfo> shown() {
        Set<String> hidden = hidden();
        List<TvInputInfo> out = new ArrayList<>();
        for (TvInputInfo in : all()) if (!hidden.contains(in.getId())) out.add(in);
        Collections.sort(out, (a, b) -> order(a) - order(b));
        return out.size() > MAX ? new ArrayList<>(out.subList(0, MAX)) : out;
    }

    private int order(TvInputInfo in) {
        switch (kind(in)) {
            case PLAYSTATION: case CONSOLE: return 0;
            case ANTENNA: return 1;
            case WII: return 2;
            default: return 3;
        }
    }

    TvInputInfo byId(String id) {
        for (TvInputInfo in : all()) if (in.getId().equals(id)) return in;
        return null;
    }

    // The name given on the TV, else the TV's own.
    String label(TvInputInfo in) {
        String name = names().get(in.getId());
        return name != null ? name : tvLabel(in);
    }

    // The TV's own name for it: "TV" for the antenna, then the name set in the TV's input settings,
    // then the one it came with ("HDMI 2").
    String tvLabel(TvInputInfo in) {
        if (in.getType() == TvInputInfo.TYPE_TUNER) return "TV";
        for (CharSequence s : new CharSequence[] {in.loadCustomLabel(context), in.loadLabel(context)})
            if (s != null && s.length() > 0) return s.toString();
        return in.getType() == TvInputInfo.TYPE_COMPOSITE ? "AV" : "HDMI";
    }

    Kind kind(TvInputInfo in) {
        if (in.getType() == TvInputInfo.TYPE_TUNER) return Kind.ANTENNA;
        String name = label(in).toLowerCase(Locale.ROOT);
        if (name.startsWith("ps") || name.contains("playstation")) return Kind.PLAYSTATION;
        if (name.contains("xbox") || name.contains("switch")) return Kind.CONSOLE;
        if (name.contains("wii")) return Kind.WII;
        if (name.startsWith("usb")) return Kind.USB;
        return Kind.OTHER;
    }

    // Consoles get the TV's quickest picture (see Tv.gameMode).
    boolean console(TvInputInfo in) {
        Kind k = kind(in);
        return k == Kind.PLAYSTATION || k == Kind.CONSOLE || k == Kind.WII;
    }

    // Each kind's colour (0xRRGGBB), none repeated on the page: PlayStation indigo (apart from
    // Movistar's blue), Wii violet, the antenna gold (apart from USB-C's orange).
    int colour(TvInputInfo in) {
        switch (kind(in)) {
            case PLAYSTATION: return 0x4F6BFF;
            case WII: return 0xA678FF;
            case ANTENNA: return 0xF5C518;
            case CONSOLE: return 0x3CCB71;
            default: return 0xFF7A1A;
        }
    }

    // Its symbol in its colour: a proper one shipped here for PlayStation, the antenna, Wii and USB,
    // else a line icon.
    Drawable symbol(TvInputInfo in) {
        String res;
        switch (kind(in)) {
            case PLAYSTATION: res = "sym_ps"; break;
            case ANTENNA: res = "sym_tv"; break;
            case WII: res = "sym_wii"; break;
            case USB: res = "sym_usb"; break;
            default: res = null;
        }
        int id = res == null ? 0 : context.getResources().getIdentifier(res, "drawable", context.getPackageName());
        Drawable d = id != 0 ? context.getDrawable(id).mutate()
                : new Icons(kind(in) == Kind.CONSOLE ? Icons.GAMEPAD : Icons.HDMI);
        d.setColorFilter(new PorterDuffColorFilter(0xFF000000 | colour(in), PorterDuff.Mode.SRC_IN));
        return d;
    }

    // Opens it, always from scratch: brought back from the background, the TV's own player kept the
    // input but never tuned it again, and a second visit to the PS5 stayed black.
    void open(String id) {
        Intent view = new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        try { context.startActivity(view); } catch (Exception ignored) {}
    }

    // Names given on the TV, by input id; entradas.txt until one is changed here.
    Map<String, String> names() {
        Map<String, String> out = new HashMap<>();
        String saved = prefs.getString(NAMES, null);
        if (saved == null) {
            for (String[] d : InputDefaults.NAMES) out.put(d[0], d[1]);
            return out;
        }
        for (String line : saved.split("\n")) {
            int eq = line.indexOf('=');
            if (eq > 0) out.put(line.substring(0, eq), line.substring(eq + 1));
        }
        return out;
    }

    // Saves a name; null or blank goes back to the TV's own.
    void rename(String id, String name) {
        name = name == null ? "" : name.replace("\r", "").replace("\n", "").trim();
        Map<String, String> all = names();
        if (name.isEmpty()) all.remove(id);
        else all.put(id, name);
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> e : all.entrySet()) lines.add(e.getKey() + "=" + e.getValue());
        prefs.edit().putString(NAMES, TextUtils.join("\n", lines)).apply();
    }

    // Inputs taken off the home screen; entradas.txt until one is changed here.
    Set<String> hidden() {
        String saved = prefs.getString(HIDDEN, null);
        Set<String> out = new HashSet<>();
        if (saved == null) Collections.addAll(out, InputDefaults.HIDDEN);
        else for (String id : saved.split("\n")) if (!id.isEmpty()) out.add(id);
        return out;
    }

    void hide(String id) {
        Set<String> all = hidden();
        all.add(id);
        prefs.edit().putString(HIDDEN, TextUtils.join("\n", new TreeSet<>(all))).apply();
    }
}
