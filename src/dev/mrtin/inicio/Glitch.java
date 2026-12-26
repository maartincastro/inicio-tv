package dev.mrtin.inicio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

// A glitch on a view (the date and time): for a quarter of a second the view is replaced by a
// snapshot of itself cut into horizontal bands knocked sideways, with red and cyan copies split
// apart, then it snaps back. Rare and short; between glitches it draws nothing.
final class Glitch extends View {
    private static final int MS = 260;
    private final Random random = new Random();
    private final Paint red = new Paint(), cyan = new Paint(), plain = new Paint();
    private View target;
    private Bitmap shot;
    private long start = -1;
    private final Rect src = new Rect(), dst = new Rect();

    Glitch(Context c) {
        super(c);
        red.setColorFilter(new PorterDuffColorFilter(0xB3FF2A5F, PorterDuff.Mode.SRC_IN));
        cyan.setColorFilter(new PorterDuffColorFilter(0xB32AE5FF, PorterDuff.Mode.SRC_IN));
    }

    void play(View v) {
        if (start >= 0 || v.getWidth() == 0) return;
        target = v;
        if (shot == null || shot.getWidth() != v.getWidth() || shot.getHeight() != v.getHeight())
            shot = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        shot.eraseColor(0);
        v.draw(new Canvas(shot));
        setTranslationX(v.getLeft());
        setTranslationY(v.getTop());
        v.setAlpha(0f);
        start = SystemClock.uptimeMillis();
        postOnAnimation(frame);
    }

    void cancel() {
        if (start < 0) return;
        start = -1;
        removeCallbacks(frame);
        if (target != null) target.setAlpha(1f);
        invalidate();
    }

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (start < 0) return;
            invalidate();
            if (SystemClock.uptimeMillis() - start < MS) postOnAnimation(this);
            else cancel();
        }
    };

    @Override
    protected void onDraw(Canvas c) {
        if (start < 0 || shot == null) return;
        int w = shot.getWidth(), h = shot.getHeight(), split = Math.max(3, w / 120);
        c.drawBitmap(shot, -split, 0, red);
        c.drawBitmap(shot, split, 0, cyan);
        // The picture in bands, each pushed a little left or right.
        for (int y = 0; y < h; ) {
            int band = Math.max(4, h / (6 + random.nextInt(8)));
            int dx = random.nextInt(4) == 0 ? (random.nextInt(w / 14 + 1) - w / 28) : 0;
            src.set(0, y, w, Math.min(h, y + band));
            dst.set(dx, y, w + dx, Math.min(h, y + band));
            c.drawBitmap(shot, src, dst, plain);
            y += band;
        }
    }

    @Override public boolean hasOverlappingRendering() { return false; }
}
