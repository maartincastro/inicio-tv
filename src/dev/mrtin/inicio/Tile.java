package dev.mrtin.inicio;

import android.content.Context;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

// One thing on the page that takes focus: a neon card (an app or an input) or a small icon at the
// top right. It is a stack of views drawn once: for a card the glow, a focus ring just outside it,
// the unlit card and the lit card on top; for an icon, a glass circle behind the icon. Focus steps
// them frame by frame (Android's animators are switched off on this TV, so they would jump): the
// focused one grows a few pixels and rises, its glow, ring and lit face fade in.
final class Tile {
    static final int FOCUS_MS = 180;
    private static final Interpolator EASE = new DecelerateInterpolator(1.8f);

    final String key;
    final FrameLayout box;  // positioned on the page
    final View face;        // the focusable view
    private final View glow, ring, lit, glass;
    private final int grow, rise;
    private Object running;

    // A card: `symbol` on a w x h tile in `colour`.
    Tile(Context c, Neon neon, String key, Drawable symbol, int colour, int w, int h, float scale) {
        this.key = key;
        box = new FrameLayout(c);
        box.setClipChildren(false);
        int room = Math.round(30 * scale), gap = Math.round(6 * scale);
        glow = new View(c);
        glow.setBackground(new BitmapDrawable(c.getResources(), neon.glow(colour, w, h, room)));
        glow.setAlpha(0f);
        glow.setTranslationX(-room);
        glow.setTranslationY(-room);
        box.addView(glow, new FrameLayout.LayoutParams(w + 2 * room, h + 2 * room));
        GradientDrawable outline = new GradientDrawable();
        outline.setCornerRadius(neon.radius(w, h) + gap);
        outline.setStroke(Math.round(2 * scale), 0xFF000000 | Neon.mix(colour, 0xFFFFFFFF, 0.25f) & 0xFFFFFF);
        ring = new View(c);
        ring.setBackground(outline);
        ring.setAlpha(0f);
        ring.setTranslationX(-gap);
        ring.setTranslationY(-gap);
        box.addView(ring, new FrameLayout.LayoutParams(w + 2 * gap, h + 2 * gap));
        ImageView card = new ImageView(c);
        card.setImageDrawable(new BitmapDrawable(c.getResources(), neon.card(symbol, colour, w, h, false)));
        face = card;
        box.addView(card, new FrameLayout.LayoutParams(w, h));
        ImageView on = new ImageView(c);
        on.setImageDrawable(new BitmapDrawable(c.getResources(), neon.card(symbol, colour, w, h, true)));
        on.setAlpha(0f);
        lit = on;
        box.addView(on, new FrameLayout.LayoutParams(w, h));
        glass = null;
        grow = Math.round(6 * scale);
        rise = Math.round(26 * scale);
        setUp(key);
    }

    // An icon: `icon` (size px) in a round button of side px, with glass behind it while focused.
    Tile(Context c, String key, Drawable icon, int side, int size, float scale) {
        this.key = key;
        box = new FrameLayout(c);
        box.setClipChildren(false);
        FrameLayout button = new FrameLayout(c);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0x38FFFFFF);
        glass = new View(c);
        glass.setBackground(circle);
        glass.setAlpha(0f);
        button.addView(glass, new FrameLayout.LayoutParams(side, side));
        ImageView iv = new ImageView(c);
        iv.setImageDrawable(icon);
        button.addView(iv, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        face = button;
        box.addView(button, new FrameLayout.LayoutParams(side, side));
        glow = ring = lit = null;
        grow = Math.round(6 * scale);
        rise = Math.round(26 * scale);
        setUp(key);
    }

    // A view that draws itself (the memory gauge): it only grows and rises with focus.
    Tile(String key, View view, float scale) {
        this.key = key;
        box = null;
        face = view;
        glow = ring = lit = glass = null;
        grow = Math.round(6 * scale);
        rise = Math.round(26 * scale);
        setUp(key);
    }

    private void setUp(String key) {
        face.setFocusable(true);
        face.setTag(key);
    }

    // The icon's image view, for icons that change (the network, the moon, </>).
    ImageView icon() {
        return (ImageView) ((FrameLayout) face).getChildAt(1);
    }

    // The parts that are lit while it's focused, which flicker with each glitch.
    View[] lightParts() {
        return lit == null ? new View[0] : new View[] {lit, glow, ring};
    }

    // Steps the focus change: every tile grows by the same few pixels, so big cards don't reach into
    // their neighbours. Only the tile in front and the one just left ever move.
    void focus(final boolean has) {
        int width = face.getWidth() > 0 ? face.getWidth() : face.getLayoutParams().width;
        final float s0 = face.getScaleX(), s1 = has && width > 0 ? 1f + grow * 2f / width : 1f;
        final float z0 = face.getTranslationZ(), z1 = has ? rise : 0;
        final View[] fades = glass != null ? new View[] {glass} : lit != null ? new View[] {ring, glow, lit} : new View[0];
        final float[] a0 = new float[fades.length];
        for (int i = 0; i < fades.length; i++) a0[i] = fades[i].getAlpha();
        final float a1 = has ? 1f : 0f;
        final long start = SystemClock.uptimeMillis();
        final Object run = new Object();
        running = run;
        face.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        face.postOnAnimation(new Runnable() {
            @Override public void run() {
                if (running != run) return;
                float t = Math.min(1f, (SystemClock.uptimeMillis() - start) / (float) FOCUS_MS);
                float e = EASE.getInterpolation(t), s = s0 + (s1 - s0) * e;
                face.setScaleX(s);
                face.setScaleY(s);
                face.setTranslationZ(z0 + (z1 - z0) * e);
                for (int i = 0; i < fades.length; i++) {
                    View v = fades[i];
                    if (v != glass) {
                        v.setScaleX(s);
                        v.setScaleY(s);
                    }
                    v.setAlpha(a0[i] + (a1 - a0[i]) * e);
                    if (v == lit) v.setTranslationZ(face.getTranslationZ());
                }
                if (t < 1f) face.postOnAnimation(this);
                else {
                    running = null;
                    face.setLayerType(View.LAYER_TYPE_NONE, null);
                }
            }
        });
    }
}
