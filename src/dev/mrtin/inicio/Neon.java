package dev.mrtin.inicio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// How the cards look. A card is a dark tile with its symbol and a thin outline; focused, it is lit
// from inside in its colour and glows. Everything here is drawn once, into bitmaps, when the page
// is built: moving the focus only scales and fades them (see Tile).
final class Neon {
    static final int TILE = 0xFF1A2029;   // a shade off the page
    static final int NO_COLOUR = 0x9AA4B2; // cards without a colour of their own

    // Each app's colour (0xRRGGBB): its outline, glow and the light it casts on the page. Taken from
    // its brand, and kept apart from the others so no two cards on the page share one.
    private static final Map<String, Integer> COLOURS = new HashMap<>();
    static {
        COLOURS.put("com.netflix.ninja", 0xE50914);
        COLOURS.put("com.google.android.youtube.tv", 0xF2F2F2); // white: not a second red by Netflix
        COLOURS.put("com.rblive.app", 0x019DF4);              // shown as Movistar+
        COLOURS.put("com.spotify.tv.android", 0x1ED760);
        COLOURS.put("tv.twitch.android.app", 0x9146FF);
        COLOURS.put("com.kick.mobile", 0x53FC18);
        COLOURS.put("tv.accedo.mitele_xdk", 0x6A3CFF);
        COLOURS.put("com.dailymotion.dailymotion", 0x0066DC);
        COLOURS.put("com.tcl.browser", 0xFF7139);             // shown with Firefox's logo
        COLOURS.put("com.esaba.downloader", 0xFF3D8B);        // magenta, apart from Firefox's orange
        COLOURS.put("octohide.vpn", 0x19D3A2);
        COLOURS.put("com.android.vending", 0x01A26F);
    }

    // Symbols shipped in res/drawable-nodpi, for apps whose own TV icon is a whole square or has more
    // than one colour (logos here are one colour, see CLAUDE.md). A name ending in _mono is a flat
    // white shape, tinted with the app's colour; the others are shown as they are.
    private static final Map<String, String> SYMBOLS = new HashMap<>();
    static {
        SYMBOLS.put("com.google.android.youtube.tv", "sym_youtube_mono");
        SYMBOLS.put("com.netflix.ninja", "sym_netflix");
        SYMBOLS.put("com.rblive.app", "sym_movistar_mono");
        SYMBOLS.put("tv.twitch.android.app", "sym_twitch_mono");
        SYMBOLS.put("com.dailymotion.dailymotion", "sym_dailymotion_mono");
        SYMBOLS.put("tv.accedo.mitele_xdk", "sym_mediaset_es_mono");
        SYMBOLS.put("com.kick.mobile", "sym_kick_mono");
        SYMBOLS.put("com.tcl.browser", "sym_firefox");
        SYMBOLS.put("octohide.vpn", "sym_vpn_mono");
        SYMBOLS.put("com.android.vending", "sym_play_mono");
    }
    // Flat white symbols given depth in their colour (see shaded): Downloader's D and the VPN.
    private static final List<String> SHADED = Arrays.asList("com.esaba.downloader", "octohide.vpn");

    private final Context context;
    private final float scale;

    Neon(Context context, float scale) {
        this.context = context;
        this.scale = scale;
    }

    private float px(float v) { return v * scale; }

    static Integer colourOf(String pkg) { return COLOURS.get(pkg); }

    // Circles for the square cards (the inputs), rounded corners for the rest.
    float radius(int w, int h) { return w == h ? w / 2f : px(26); }

    // The card itself, unlit (grey symbol, faint outline) or lit (washed in its colour from the middle,
    // brighter just inside the outline, and the symbol in its own colours).
    Bitmap card(Drawable symbol, int colour, int w, int h, boolean lit) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float edge = Math.max(2f, px(2)), r = radius(w, h);
        RectF shape = new RectF(edge / 2, edge / 2, w - edge / 2, h - edge / 2);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(TILE);
        c.drawRoundRect(shape, r, r, paint);
        int rgb = colour & 0xFFFFFF;
        if (lit) {
            c.save();
            Path clip = new Path();
            clip.addRoundRect(shape, r, r, Path.Direction.CW);
            c.clipPath(clip);
            Paint wash = new Paint(Paint.ANTI_ALIAS_FLAG);
            wash.setShader(new RadialGradient(w / 2f, h / 2f, w * 0.62f, 0x40000000 | rgb, rgb, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, wash);
            Paint tube = new Paint(Paint.ANTI_ALIAS_FLAG);
            tube.setStyle(Paint.Style.STROKE);
            tube.setStrokeWidth(px(18));
            tube.setColor(0x66000000 | rgb);
            tube.setMaskFilter(new BlurMaskFilter(px(14), BlurMaskFilter.Blur.NORMAL));
            c.drawRoundRect(shape, r, r, tube);
            c.restore();
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(edge);
        paint.setColor(lit ? 0xE6000000 | rgb : 0x3DFFFFFF);
        c.drawRoundRect(shape, r, r, paint);
        if (symbol != null) drawSymbol(c, symbol, w, h, lit);
        return out;
    }

    // The symbol centred with room around it, keeping its shape: wide logos get more width (very wide
    // wordmarks most of the card), tall ones a little more height. Unlit, it is a lifted grey, so dark
    // logos read the same as light ones.
    private void drawSymbol(Canvas c, Drawable symbol, int w, int h, boolean lit) {
        int side = Math.round(w == h ? h * 0.46f : Math.min(h * 0.45f, w * 0.36f));
        int iw = symbol.getIntrinsicWidth(), ih = symbol.getIntrinsicHeight();
        float ratio = ih > 0 ? (float) iw / ih : 1f;
        int dw = side, dh = side;
        if (ratio > 5) dw = Math.round(Math.min(w * 0.8f, side * 4.5f));
        else if (ratio > 3) dw = Math.round(Math.min(w * 0.66f, side * 2.4f));
        else if (ratio > 1) dw = Math.round(side * Math.min(1.6f, ratio));
        if (ratio > 1) dh = Math.round(dw / ratio);
        else if (ih > iw && iw > 0) {
            dh = Math.round(side * 1.15f);
            dw = Math.round(dh * iw / (float) ih);
        }
        symbol.setBounds((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2);
        if (lit) {
            symbol.draw(c);
            return;
        }
        ColorMatrix grey = new ColorMatrix();
        grey.setSaturation(0);
        grey.postConcat(new ColorMatrix(new float[] {
                0.4f, 0, 0, 0, 105,
                0, 0.4f, 0, 0, 108,
                0, 0, 0.4f, 0, 115,
                0, 0, 0, 0.75f, 0}));
        Paint dim = new Paint();
        dim.setColorFilter(new ColorMatrixColorFilter(grey));
        c.saveLayer(null, dim);
        symbol.draw(c);
        c.restore();
    }

    // The glow behind a card: its shape in its colour, blurred, with `room` around it.
    Bitmap glow(int colour, int w, int h, int room) {
        Bitmap out = Bitmap.createBitmap(w + 2 * room, h + 2 * room, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xCC000000 | (colour & 0xFFFFFF));
        p.setMaskFilter(new BlurMaskFilter(room * 0.4f, BlurMaskFilter.Blur.NORMAL));
        float r = radius(w, h);
        new Canvas(out).drawRoundRect(new RectF(room, room, room + w, room + h), r, r, p);
        return out;
    }

    // An app's symbol: one shipped here, else the foreground of its adaptive icon (the logo without
    // its square), else its whole icon. Shaded apps get depth in their colour.
    Drawable symbolOf(String pkg) {
        Integer tint = colourOf(pkg);
        int size = Math.round(px(160));
        String own = SYMBOLS.get(pkg);
        int id = own == null ? 0 : context.getResources().getIdentifier(own, "drawable", context.getPackageName());
        if (id != 0) {
            Drawable d = context.getDrawable(id).mutate();
            if (SHADED.contains(pkg) && tint != null) return shaded(render(d, size, -size / 8), 0xFF000000 | tint);
            if (own.endsWith("_mono") && tint != null)
                d.setColorFilter(new PorterDuffColorFilter(0xFF000000 | tint, PorterDuff.Mode.SRC_IN));
            return d;
        }
        try {
            Drawable icon = context.getPackageManager().getApplicationIcon(pkg);
            if (!(icon instanceof AdaptiveIconDrawable)) return icon;
            // An adaptive icon's foreground is a 108-unit square of which the middle 72 show; shaded
            // symbols are drawn further in, as their shadow and edge need room.
            Drawable fg = ((AdaptiveIconDrawable) icon).getForeground();
            Bitmap b = render(fg, size, -(SHADED.contains(pkg) ? size / 2 : size / 4));
            if (SHADED.contains(pkg) && tint != null) return shaded(b, 0xFF000000 | tint);
            return new BitmapDrawable(context.getResources(), b);
        } catch (Exception e) {
            return null;
        }
    }

    // A drawable drawn into a size x size bitmap, reaching `inset` px past its edges (negative: out).
    private static Bitmap render(Drawable d, int size, int inset) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        d.setBounds(inset, inset, size - inset, size - inset);
        d.draw(new Canvas(b));
        return b;
    }

    // A flat white shape in one hue with some depth: a soft shadow under it, a deeper edge below it,
    // and its face shaded from a light tint at the top to a deeper shade at the bottom.
    private Drawable shaded(Bitmap mask, int colour) {
        int n = mask.getWidth(), depth = Math.max(2, n / 32), room = n / 8;
        Bitmap out = Bitmap.createBitmap(n + 2 * room, n + 2 * room, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint blur = new Paint();
        blur.setMaskFilter(new BlurMaskFilter(n / 20f, BlurMaskFilter.Blur.NORMAL));
        int[] offset = new int[2];
        Bitmap shadow = mask.extractAlpha(blur, offset);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xB3000000);
        c.drawBitmap(shadow, room + offset[0], room + offset[1] + depth * 3, p);
        p.setColorFilter(new PorterDuffColorFilter(mix(colour, 0xFF000000, 0.55f), PorterDuff.Mode.SRC_IN));
        for (int i = depth; i >= 1; i--) c.drawBitmap(mask, room, room + i, p);
        Bitmap face = mask.copy(Bitmap.Config.ARGB_8888, true);
        Paint shade = new Paint();
        shade.setShader(new LinearGradient(0, n * 0.15f, 0, n * 0.85f,
                new int[] {mix(colour, 0xFFFFFFFF, 0.45f), colour, mix(colour, 0xFF000000, 0.3f)}, null,
                Shader.TileMode.CLAMP));
        shade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        new Canvas(face).drawRect(0, 0, n, n, shade);
        c.drawBitmap(face, room, room, null);
        return new BitmapDrawable(context.getResources(), out);
    }

    // a and b mixed, channel by channel (alpha too): t = 0 is a, 1 is b.
    static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int x = (a >>> shift) & 0xFF, y = (b >>> shift) & 0xFF;
            out |= Math.round(x + (y - x) * t) << shift;
        }
        return out;
    }
}
