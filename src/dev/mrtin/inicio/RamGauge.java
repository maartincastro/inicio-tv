package dev.mrtin.inicio;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

// How full the TV's memory is, as a neon ring like the input circles: the arc fills with the share
// in use, in the colour the page is glowing with (it follows the focused card), with the
// percentage in the middle.
// It reads the memory every 10 seconds while the home screen is showing, and only redraws then.
final class RamGauge extends View {
    private static final int EVERY_MS = 10000;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG),
            glow = new Paint(Paint.ANTI_ALIAS_FLAG), number = new Paint(Paint.ANTI_ALIAS_FLAG),
            label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
    private int used = -1; // percent
    private String note; // shown instead of "RAM" for a moment, like "-180 MB" after freeing memory
    private final Runnable clearNote = () -> { note = null; invalidate(); };

    RamGauge(Context c, float stroke, Typeface face) {
        super(c);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(stroke);
        track.setColor(0x3DFFFFFF);
        fill.setColor(0xFF1A2029);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(stroke);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(0xFFFFFFFF);
        glow.set(arc);
        glow.setStrokeWidth(stroke * 3);
        glow.setMaskFilter(new BlurMaskFilter(stroke * 2.5f, BlurMaskFilter.Blur.NORMAL));
        number.setTypeface(face);
        number.setTextAlign(Paint.Align.CENTER);
        number.setColor(0xF2FFFFFF);
        label.setTypeface(face);
        label.setTextAlign(Paint.Align.CENTER);
        label.setColor(0x99FFFFFF);
        label.setLetterSpacing(0.2f);
        setLayerType(LAYER_TYPE_SOFTWARE, null); // the blurred glow needs software drawing
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            read();
            postDelayed(this, EVERY_MS);
        }
    };

    void start() {
        removeCallbacks(tick);
        tick.run();
    }

    void stop() {
        removeCallbacks(tick);
    }

    private void read() {
        ActivityManager am = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return;
        am.getMemoryInfo(info);
        if (info.totalMem <= 0) return;
        int now = Math.round(100f * (info.totalMem - info.availMem) / info.totalMem);
        if (now != used) {
            used = now;
            invalidate();
        }
    }

    // How full the memory is, as a colour: green below 60%, yellow to 70%, red from 70%.
    int statusColour() {
        if (used < 0) read();
        return used < 60 ? 0x3CCB71 : used < 70 ? 0xF5C518 : 0xFF4D4D;
    }

    // Reads the memory now, and shows a note under the number for a few seconds.
    void refresh(String shown) {
        note = shown;
        removeCallbacks(clearNote);
        postDelayed(clearNote, 4000);
        read();
        invalidate();
    }

    long available() {
        ActivityManager am = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return 0;
        am.getMemoryInfo(info);
        return info.availMem;
    }

    // How much the ring's neon is lit (1 normally, less while it flickers); the number stays as it is.
    private float light = 1f;

    void setLight(float k) {
        if (light == k) return;
        light = k;
        invalidate();
    }

    // The arc's colour, set as the page's glow changes.
    void setColour(int colour) {
        if (arc.getColor() == (0xFF000000 | colour)) return;
        arc.setColor(0xFF000000 | colour);
        glow.setColor(0x99000000 | (colour & 0xFFFFFF));
        invalidate();
    }

    // The flush, played when memory is freed: the arc swirls faster and faster as it shrinks and
    // spirals into the middle, like water down a drain; a little flash ("plop"); then the ring fills
    // back up from nothing to the new share, with a small overshoot. Only this small view redraws.
    private static final int SWIRL_MS = 900, PLOP_MS = 200, FILL_MS = 500;
    private long flushStart = -1;
    private int flushFrom, flushTo = -1; // percent before, and after (-1 until it's measured)
    private final Paint plop = new Paint(Paint.ANTI_ALIAS_FLAG);

    void startFlush() {
        if (used < 0) read();
        flushFrom = Math.max(0, used);
        flushTo = -1;
        flushStart = android.os.SystemClock.uptimeMillis();
        removeCallbacks(flushFrame);
        postOnAnimation(flushFrame);
    }

    // The memory after freeing: the fill plays to it once the plop is over.
    void endFlush(String shown) {
        read();
        flushTo = Math.max(0, used);
        refresh(shown);
    }

    private final Runnable flushFrame = new Runnable() {
        @Override public void run() {
            invalidate();
            long t = android.os.SystemClock.uptimeMillis() - flushStart;
            if (flushTo < 0 || t < SWIRL_MS + PLOP_MS + FILL_MS) postOnAnimation(this);
            else flushStart = -1;
        }
    };

    private boolean drawFlush(Canvas c, float w, float h, float s) {
        if (flushStart < 0) return false;
        long t = android.os.SystemClock.uptimeMillis() - flushStart;
        number.setTextSize(h * 0.24f);
        label.setTextSize(h * 0.1f);
        if (t < SWIRL_MS) {
            float p = t / (float) SWIRL_MS, in = (w / 2 - s) * 0.7f * p * p;
            box.set(s + in, s + in, w - s - in, h - s - in);
            float start = -90 + 1080 * p * p, sweep = 360f * flushFrom / 100 * (1 - p);
            c.drawArc(box, start, sweep, false, glow);
            c.drawArc(box, start, sweep, false, arc);
            number.setAlpha(Math.round(242 * (1 - p)));
            c.drawText(flushFrom + "%", w / 2, h / 2 + h * 0.06f, number);
            number.setAlpha(242);
            return true;
        }
        if (t < SWIRL_MS + PLOP_MS || flushTo < 0) {
            float p = Math.min(1f, (t - SWIRL_MS) / (float) PLOP_MS);
            plop.setColor(arc.getColor());
            plop.setAlpha(Math.round(255 * (1 - p)));
            c.drawCircle(w / 2, h / 2, w * (0.04f + 0.14f * p), plop);
            return true;
        }
        float p = Math.min(1f, (t - SWIRL_MS - PLOP_MS) / (float) FILL_MS), q = p - 1;
        float e = 1 + 2.70158f * q * q * q + 1.70158f * q * q; // ease out with a little overshoot
        box.set(s, s, w - s, h - s);
        float sweep = 360f * flushTo / 100 * e;
        c.drawArc(box, -90, sweep, false, glow);
        c.drawArc(box, -90, sweep, false, arc);
        c.drawText(Math.round(flushTo * Math.min(1f, e)) + "%", w / 2, h / 2 + h * 0.06f, number);
        c.drawText(note != null ? note : "RAM", w / 2, h / 2 + h * 0.22f, label);
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), s = track.getStrokeWidth() * 2.5f;
        box.set(s, s, w - s, h - s);
        // Filled like the input circles, so the cable runs behind it rather than through it.
        c.drawOval(box, fill);
        c.drawOval(box, track);
        if (drawFlush(c, w, h, s)) return;
        if (used < 0) return;
        float sweep = 360f * used / 100;
        int ga = glow.getAlpha(), aa = arc.getAlpha();
        glow.setAlpha(Math.round(ga * light));
        arc.setAlpha(Math.round(aa * (0.25f + 0.75f * light)));
        c.drawArc(box, -90, sweep, false, glow);
        c.drawArc(box, -90, sweep, false, arc);
        glow.setAlpha(ga);
        arc.setAlpha(aa);
        number.setTextSize(h * 0.24f);
        label.setTextSize(h * 0.1f);
        c.drawText(used + "%", w / 2, h / 2 + h * 0.06f, number);
        c.drawText(note != null ? note : "RAM", w / 2, h / 2 + h * 0.22f, label);
    }
}
