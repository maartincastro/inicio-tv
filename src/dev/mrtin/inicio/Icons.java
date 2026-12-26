package dev.mrtin.inicio;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

// The home screen's line icons, drawn in code so the app ships no image for them. Each shape is
// built on a 100 x 100 grid and stroked in white with round ends; the drawable scales it to its
// bounds and can be tinted like any other (setColorFilter).
final class Icons extends Drawable {
    interface Shape { void build(Path p); }

    private static final Path.Direction CW = Path.Direction.CW;

    // Nine dots in a square: every app that isn't on the home screen.
    static final Shape APPS = p -> {
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 3; col++) p.addCircle(22 + col * 28, 22 + row * 28, 6, CW);
    };

    // A cog with eight flat teeth around a hole: Settings.
    static final Shape SETTINGS = p -> {
        for (int tooth = 0; tooth < 8; tooth++) {
            double a = Math.toRadians(tooth * 45);
            point(p, tooth == 0, a - 0.30, 30);
            point(p, false, a - 0.17, 42);
            point(p, false, a + 0.17, 42);
            point(p, false, a + 0.30, 30);
        }
        p.close();
        p.addCircle(50, 50, 12, CW);
    };

    // A sun, a disc with eight short rays: the picture menu, where brightness lives.
    static final Shape SUN = p -> {
        p.addCircle(50, 50, 16, CW);
        for (int ray = 0; ray < 8; ray++) {
            double a = Math.toRadians(ray * 45);
            point(p, true, a, 28);
            point(p, false, a, 40);
        }
    };

    // A crescent: a disc with a smaller one bitten out of its top right. The sleep timer.
    static final Shape MOON = p -> {
        Path disc = new Path(), bite = new Path();
        disc.addCircle(46, 54, 34, CW);
        bite.addCircle(68, 36, 28, CW);
        disc.op(bite, Path.Op.DIFFERENCE);
        p.addPath(disc);
    };

    // Wi-Fi: a dot and up to three arcs fanning out above it.
    static Shape wifi(int arcs) {
        return p -> {
            p.addCircle(50, 80, 3, CW);
            for (int i = 1; i <= arcs; i++) {
                float r = 18 + (i - 1) * 20;
                p.addArc(50 - r, 80 - r, 50 + r, 80 + r, 225, 90);
            }
        };
    }

    // A line across, over a dimmed Wi-Fi fan: no network.
    static final Shape OFFLINE = p -> {
        p.moveTo(22, 18);
        p.lineTo(78, 86);
    };

    // The front of a network socket: its frame, the latch below and three contacts inside.
    static final Shape ETHERNET = p -> {
        p.addRoundRect(14, 20, 86, 68, 6, 6, CW);
        p.moveTo(38, 68);
        p.lineTo(38, 82);
        p.lineTo(62, 82);
        p.lineTo(62, 68);
        for (int x = 34; x <= 66; x += 16) {
            p.moveTo(x, 32);
            p.lineTo(x, 44);
        }
    };

    // </>: the developer options.
    static final Shape CODE = p -> code(p, 1f);

    // </> smaller, inside a ring: the developer options with something to look at (issue #12).
    static final Shape CODE_RINGED = p -> {
        code(p, 0.58f);
        p.addCircle(50, 50, 43, CW);
    };

    // An HDMI plug seen from the front: any input that isn't one of the known boxes.
    static final Shape HDMI = p -> {
        p.moveTo(12, 36);
        p.lineTo(88, 36);
        p.lineTo(88, 54);
        p.lineTo(77, 66);
        p.lineTo(23, 66);
        p.lineTo(12, 54);
        p.close();
        p.moveTo(32, 51);
        p.lineTo(68, 51);
    };

    // A controller: a console without a symbol of its own.
    static final Shape GAMEPAD = p -> {
        p.addRoundRect(8, 30, 92, 74, 22, 22, CW);
        p.moveTo(22, 52);
        p.lineTo(40, 52);
        p.moveTo(31, 43);
        p.lineTo(31, 61);
        p.addCircle(66, 47, 4, CW);
        p.addCircle(76, 57, 4, CW);
    };

    private static void code(Path p, float k) {
        float[] lines = {34, 28, 14, 50, 34, 72, 66, 28, 86, 50, 66, 72};
        for (int i = 0; i < lines.length; i += 6) {
            p.moveTo(in(lines[i], k), in(lines[i + 1], k));
            p.lineTo(in(lines[i + 2], k), in(lines[i + 3], k));
            p.lineTo(in(lines[i + 4], k), in(lines[i + 5], k));
        }
        p.moveTo(in(58, k), in(22, k));
        p.lineTo(in(42, k), in(78, k));
    }

    // A coordinate scaled by k towards the middle of the grid.
    private static float in(float v, float k) { return 50 + (v - 50) * k; }

    // A point at angle a (radians, 0 at the top, clockwise) and radius r from the middle.
    private static void point(Path p, boolean move, double a, float r) {
        float x = (float) (50 + r * Math.sin(a)), y = (float) (50 - r * Math.cos(a));
        if (move) p.moveTo(x, y);
        else p.lineTo(x, y);
    }

    private final Path path = new Path(), scaled = new Path();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Matrix matrix = new android.graphics.Matrix();

    Icons(Shape shape) {
        shape.build(path);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(0xEBFFFFFF);
    }

    @Override
    public void draw(Canvas c) {
        float s = getBounds().width() / 100f;
        matrix.setScale(s, s);
        matrix.postTranslate(getBounds().left, getBounds().top);
        path.transform(matrix, scaled);
        paint.setStrokeWidth(6.5f * s);
        c.drawPath(scaled, paint);
    }

    @Override public void setAlpha(int a) { paint.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return 44; }
    @Override public int getIntrinsicHeight() { return 44; }
}
