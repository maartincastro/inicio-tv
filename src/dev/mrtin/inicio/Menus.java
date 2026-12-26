package dev.mrtin.inicio;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.util.List;

// The home screen's menus, in its own dark glass: a small one that drops down from a tile, a panel
// down the right side for longer lists, and a box to type a name. Back closes any of them.
final class Menus {
    interface Pick { void at(int which); }
    interface Icon { Drawable at(int which) throws Exception; }
    interface Done { void with(String text); }

    private static final int GLASS = 0xFF231D1F, GLASS_EDGE = 0x17FFFFFF, FOCUS = 0x38FFFFFF;
    private static Typeface regular, semibold;
    private final Activity activity;
    private final float scale;

    Menus(Activity activity, float scale) {
        this.activity = activity;
        this.scale = scale;
    }

    private int px(float v) { return Math.round(v * scale); }

    // Xiaomi's own typeface (MiLan Pro), which the TV doesn't register by name; else the system's.
    static Typeface regular() { fonts(); return regular; }
    static Typeface semibold() { fonts(); return semibold; }
    static Typeface font(String path, Typeface fallback) {
        try { return new File(path).exists() ? Typeface.createFromFile(path) : fallback; }
        catch (Exception e) { return fallback; }
    }
    private static void fonts() {
        if (regular != null) return;
        regular = font("/system/fonts/MILanPro_Normal.ttf", Typeface.create("sans-serif", Typeface.NORMAL));
        semibold = font("/system/fonts/MILanPro_SemiBold.ttf", Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    TextView text(float size, int colour, Typeface face) {
        TextView t = new TextView(activity);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        t.setTextColor(colour);
        t.setTypeface(face);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private GradientDrawable glass(float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(radius));
        g.setColor(GLASS);
        g.setStroke(Math.max(1, px(2)), GLASS_EDGE);
        return g;
    }

    // Drops down under the tile, lined up with it as drawn (a focused tile is scaled up), and opens
    // above it when there's no room below. Kept on screen when it opens from an icon at the right.
    void dropdown(View anchor, String[] items, Pick pick) {
        Dialog d = new Dialog(activity, android.R.style.Theme_Material_Dialog_NoActionBar);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = px(10), row = px(64), side = px(22);
        list.setPadding(pad, pad, pad, pad);
        list.setBackground(glass(26));
        float widest = 0;
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            final TextView t = text(26, 0xD9FFFFFF, regular());
            t.setText(items[i]);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(side, 0, side, 0);
            widest = Math.max(widest, t.getPaint().measureText(items[i]) + 2 * side + 2 * pad);
            final GradientDrawable focus = new GradientDrawable();
            focus.setCornerRadius(px(16));
            focus.setColor(Color.TRANSPARENT);
            t.setBackground(focus);
            t.setFocusable(true);
            t.setOnFocusChangeListener((v, has) -> {
                focus.setColor(has ? FOCUS : Color.TRANSPARENT);
                t.setTextColor(has ? Color.WHITE : 0xD9FFFFFF);
            });
            t.setOnClickListener(v -> {
                d.dismiss();
                pick.at(which);
            });
            list.addView(t, new LinearLayout.LayoutParams(-1, row));
        }
        d.setContentView(list);
        int[] at = new int[2];
        anchor.getLocationOnScreen(at);
        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        int screenH = activity.getResources().getDisplayMetrics().heightPixels;
        int w = Math.max(Math.max(Math.round(anchor.getWidth() * anchor.getScaleX()), px(320)), (int) Math.ceil(widest));
        int h = items.length * row + 2 * pad;
        int y = at[1] + Math.round(anchor.getHeight() * anchor.getScaleY()) + px(64);
        if (y + h > screenH - px(24)) y = at[1] - h - px(16);
        Window win = d.getWindow();
        win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        win.setGravity(Gravity.TOP | Gravity.START);
        WindowManager.LayoutParams lp = win.getAttributes();
        lp.x = Math.min(at[0], screenW - w - px(96));
        lp.y = y;
        lp.width = w;
        lp.height = h;
        win.setAttributes(lp);
        d.show();
    }

    // A panel down the right: a title and one row per choice. icon (or null) puts an icon of size px
    // by each row, loaded as rows appear.
    void panel(String title, final List<String> rows, final Icon icon, final int size, final Pick pick) {
        final Dialog d = new Dialog(activity, android.R.style.Theme_Material_Dialog_NoActionBar);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(48), px(92), px(48), px(48));
        TextView head = text(40, Color.WHITE, semibold());
        head.setText(title);
        head.setPadding(px(24), 0, px(24), 0);
        box.addView(head);
        ListView list = new ListView(activity);
        list.setDivider(null);
        list.setVerticalScrollBarEnabled(false);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        GradientDrawable focus = new GradientDrawable();
        focus.setCornerRadius(px(26));
        focus.setColor(FOCUS);
        list.setSelector(focus);
        final Drawable[] icons = new Drawable[rows.size()];
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return rows.size(); }
            @Override public Object getItem(int i) { return rows.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup parent) {
                TextView t = old != null ? (TextView) old : text(30, 0xE6FFFFFF, regular());
                t.setText(rows.get(i));
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setMinHeight(px(88));
                t.setPadding(px(24), 0, px(24), 0);
                if (icon != null && icons[i] == null) {
                    try { icons[i] = icon.at(i); }
                    catch (Exception e) { icons[i] = new ColorDrawable(Color.TRANSPARENT); }
                    icons[i].setBounds(0, 0, size, size);
                }
                t.setCompoundDrawablesRelative(icon != null ? icons[i] : null, null, null, null);
                t.setCompoundDrawablePadding(px(24));
                return t;
            }
        });
        list.setOnItemClickListener((parent, v, i, id) -> {
            d.dismiss();
            pick.at(i);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
        lp.topMargin = px(36);
        box.addView(list, lp);
        d.setContentView(box);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0xF7161113));
        w.setLayout(px(640), -1);
        w.setGravity(Gravity.END);
        w.setDimAmount(0.5f);
        d.show();
    }

    void panel(String title, List<String> rows, Pick pick) {
        panel(title, rows, null, 0, pick);
    }

    // A box to type a name with the TV's keyboard, starting from `initial`, all selected.
    void askText(String title, String initial, final Done done) {
        AlertDialog.Builder b = new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert);
        final EditText field = new EditText(b.getContext());
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(24)});
        field.setText(initial);
        field.setSelectAllOnFocus(true);
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(32));
        field.setTextColor(Color.WHITE);
        FrameLayout box = new FrameLayout(b.getContext());
        box.setPadding(px(40), px(16), px(40), 0);
        box.addView(field, new FrameLayout.LayoutParams(-1, -2));
        final AlertDialog dialog = b.setTitle(title).setView(box)
                .setPositiveButton(android.R.string.ok, null).setNegativeButton(android.R.string.cancel, null).create();
        final Runnable save = () -> {
            dialog.dismiss();
            done.with(field.getText().toString());
        };
        field.setOnEditorActionListener((v, action, ev) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            save.run();
            return true;
        });
        Window w = dialog.getWindow();
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        w.setBackgroundDrawable(glass(26));
        dialog.show();
        w.setLayout(px(800), ViewGroup.LayoutParams.WRAP_CONTENT);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> save.run());
        field.requestFocus();
        field.post(() -> {
            ((InputMethodManager) activity.getSystemService(Activity.INPUT_METHOD_SERVICE))
                    .showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
            // Some TV keyboards move the cursor as they open: select it all again once they're up.
            field.postDelayed(() -> {
                if (dialog.isShowing() && field.hasFocus() && initial.equals(field.getText().toString())) field.selectAll();
            }, 500);
        });
    }
}
