package kz.drakkkkon.podpiski.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Внешний вид: цвета, шрифты, кнопки, карточки. */
public final class Ui {
    public static final int BG = 0xff0e1014, CARD = 0xff181b21, CARD2 = 0xff21252d, INK = 0xfff3f5f7, MUTE = 0xff9aa3ae,
            ACC = 0xffc8f169, AINK = 0xff14180a, LINE = 0xff2a2f38, WARN = 0xffffb86b, BAD = 0xffff8a80;
    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private final Context c;
    private final float density;
    private final Typeface[] manrope = new Typeface[3];
    private Typeface head, headMedium;

    public Ui(Context context) {
        c = context;
        density = context.getResources().getDisplayMetrics().density;
        manrope[0] = font("manrope", 500);
        manrope[1] = font("manrope", 700);
        manrope[2] = font("manrope", 800);
        head = font("unbounded", 700);
        headMedium = font("unbounded", 500);
    }

    private Typeface font(String name, int weight) {
        try {
            Typeface t = new Typeface.Builder(c.getAssets(), "fonts/" + name + ".ttf").setFontVariationSettings("'wght' " + weight).setWeight(weight).build();
            if (t != null) return t;
        } catch (RuntimeException ignored) {
        }
        return Typeface.create(Typeface.DEFAULT, weight >= 700 ? Typeface.BOLD : Typeface.NORMAL);
    }

    public int dp(float v) { return Math.round(v * density); }

    public static int color(String hex, int fallback) {
        try {
            return Color.parseColor(hex);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    // ---------- текст ----------
    private TextView base(CharSequence s, float size, int color, Typeface face) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(face);
        t.setIncludeFontPadding(false);
        return t;
    }

    public TextView text(CharSequence s, float size, int color) { return base(s, size, color, manrope[0]); }
    public TextView bold(CharSequence s, float size, int color) { return base(s, size, color, manrope[1]); }
    public TextView heavy(CharSequence s, float size, int color) { return base(s, size, color, manrope[2]); }
    public TextView head(CharSequence s, float size, int color) { return base(s, size, color, head); }
    public TextView headLight(CharSequence s, float size, int color) { return base(s, size, color, headMedium); }

    public static TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    // ---------- блоки ----------
    public GradientDrawable shape(int fill, float radius, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    public LinearLayout column() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    public LinearLayout.LayoutParams lp(int w, int h, float weight) { return new LinearLayout.LayoutParams(w, h, weight); }

    /** добавить на всю ширину с отступом сверху */
    public <T extends View> T add(LinearLayout parent, T child, float top) {
        LinearLayout.LayoutParams p = lp(MATCH, WRAP);
        p.topMargin = dp(top);
        parent.addView(child, p);
        return child;
    }

    public LinearLayout panel(int fill, float radius, float pad) {
        LinearLayout l = column();
        l.setBackground(shape(fill, radius, 0));
        l.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        return l;
    }

    /** нажимаемое: рябь и лёгкое «вдавливание» */
    public void pressable(View v, float radius, Runnable action) {
        if (v.getBackground() != null) v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff), null, shape(0xffffffff, radius, 0)));
        else v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff), null, shape(0xffffffff, radius, 0)));
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(x -> action.run());
        v.setOnTouchListener((x, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) x.animate().scaleX(.97f).scaleY(.97f).setDuration(90).start();
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) x.animate().scaleX(1).scaleY(1).setDuration(160).start();
            return false;
        });
    }

    public ImageView icon(int res, int color, float size) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(color));
        i.setLayoutParams(lp(dp(size), dp(size)));
        return i;
    }

    public ImageView iconButton(int res, String label, Runnable action) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(INK));
        i.setContentDescription(label);
        i.setPadding(dp(13), dp(13), dp(13), dp(13));
        i.setBackground(shape(CARD, 16, LINE));
        pressable(i, 16, action);
        i.setLayoutParams(lp(dp(46), dp(46)));
        return i;
    }

    public static final int PRIMARY = 0, OUTLINE = 1, DANGER = 2;

    public TextView button(String label, int style, Runnable action) {
        TextView b = heavy(label, style == PRIMARY ? 15 : 14, style == PRIMARY ? AINK : style == DANGER ? BAD : INK);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        b.setMinHeight(dp(style == PRIMARY ? 54 : 48));
        b.setBackground(style == PRIMARY ? shape(ACC, 20, 0) : shape(0, 20, style == DANGER ? 0xff5a2b2b : LINE));
        pressable(b, 20, action);
        return b;
    }

    public TextView note(String s) {
        TextView t = bold(s, 13, WARN);
        t.setLineSpacing(0, 1.25f);
        t.setBackground(shape(0xff2a2116, 16, 0));
        t.setPadding(dp(14), dp(12), dp(14), dp(12));
        return t;
    }

    public TextView hint(String s) {
        TextView t = text(s, 13, MUTE);
        t.setLineSpacing(0, 1.3f);
        return t;
    }

    public TextView badge(String s, int fg, int bg) {
        TextView t = heavy(s, 11, fg);
        t.setBackground(shape(bg, 99, 0));
        t.setPadding(dp(8), dp(4), dp(8), dp(4));
        return t;
    }

    public EditText input(String value, String hint, int type) {
        EditText e = new EditText(c);
        e.setInputType(type);
        e.setText(value);
        e.setHint(hint);
        e.setHintTextColor(0xff626a75);
        e.setTextColor(INK);
        e.setTextSize(15);
        e.setTypeface(manrope[0]);
        e.setBackground(shape(CARD, 16, LINE));
        e.setPadding(dp(16), dp(13), dp(16), dp(13));
        e.setMinHeight(dp(48));
        if ((type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) e.setGravity(Gravity.TOP);
        return e;
    }

    /** подпись над полем */
    public LinearLayout labeled(String label, View field) {
        LinearLayout l = column();
        l.addView(bold(label, 12, MUTE));
        add(l, field, 6);
        return l;
    }
}
