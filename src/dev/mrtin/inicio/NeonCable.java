package dev.mrtin.inicio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

// The line the inputs and the memory gauge hang on. Off, a thin faint grey line; lit, a neon tube:
// a soft glow of the colour around it and a near-white core, like the gas in a real one. The lit
// tube is drawn once per colour into a bitmap; fading only changes how much of it shows, stepped
// by hand (Android's animators are off on this TV).
final class NeonCable extends View {
    private static final int FADE_MS = 350;
    private static final int OFF = 0x33FFFFFF;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG),
            core = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int colour = 0xFFFFFF; // the colour it is lit in, kept while it fades out
    private float level, from, to; // 0 off .. 1 lit
    private long start;
    private Bitmap tube; // the lit tube in `colour`
    private final Paint fade = new Paint(Paint.FILTER_BITMAP_FLAG);

    NeonCable(Context c, float thick) {
        super(c);
        line.setStrokeWidth(thick);
        glow.setStrokeWidth(thick * 4);
        glow.setMaskFilter(new BlurMaskFilter(thick * 3, BlurMaskFilter.Blur.NORMAL));
        core.setStrokeWidth(Math.max(1, thick * 0.6f));
    }

    // How much of the lit tube shows while it flickers (1 normally); off, there's nothing to flicker.
    private float flicker = 1f;

    void setFlicker(float k) {
        if (flicker == k) return;
        flicker = k;
        if (level > 0) invalidate();
    }

    // Lights it in the colour (0xRRGGBB), or turns it off for null, fading either way.
    void light(Integer c) {
        if (c != null && (c != colour || tube == null)) {
            colour = c;
            tube = null;
        }
        from = level;
        to = c != null ? 1f : 0f;
        start = SystemClock.uptimeMillis();
        removeCallbacks(step);
        postOnAnimation(step);
    }

    private final Runnable step = new Runnable() {
        @Override public void run() {
            float t = Math.min(1f, (SystemClock.uptimeMillis() - start) / (float) FADE_MS);
            float e = 1f - (1f - t) * (1f - t); // ease out
            level = from + (to - from) * e;
            invalidate();
            if (t < 1f) postOnAnimation(this);
        }
    };

    // The lit tube, drawn in software once (the blur needs it), then shown as a bitmap.
    private Bitmap tube() {
        if (tube != null || getWidth() == 0) return tube;
        tube = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(tube);
        float y = getHeight() / 2f, w = getWidth();
        glow.setColor(0xB3000000 | colour);
        line.setColor(0xFF000000 | colour);
        int r = (colour >> 16 & 255) + 255 >> 1, g = (colour >> 8 & 255) + 255 >> 1, b = (colour & 255) + 255 >> 1;
        core.setColor(0xFF000000 | r << 16 | g << 8 | b);
        c.drawLine(0, y, w, y, glow);
        c.drawLine(0, y, w, y, line);
        c.drawLine(0, y, w, y, core);
        return tube;
    }

    @Override
    protected void onDraw(Canvas c) {
        float y = getHeight() / 2f, w = getWidth();
        line.setColor(OFF);
        c.drawLine(0, y, w, y, line);
        Bitmap lit = level > 0 ? tube() : null;
        if (lit != null) {
            fade.setAlpha(Math.round(255 * level * flicker));
            c.drawBitmap(lit, 0, 0, fade);
        }
    }
}
