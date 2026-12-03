package kz.drakkkkon.podpiski.ui;

import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import kz.drakkkkon.podpiski.MainActivity;
import kz.drakkkkon.podpiski.core.Catalog;
import kz.drakkkkon.podpiski.core.Data;
import kz.drakkkkon.podpiski.core.Money;
import kz.drakkkkon.podpiski.core.Sub;

import java.time.LocalDate;

/** Один экран: прокручиваемая колонка, которую можно перестроить. */
public abstract class Screen {
    protected final MainActivity app;
    protected final Ui ui;
    public final ScrollView view;
    protected final LinearLayout body;

    protected Screen(MainActivity app) {
        this.app = app;
        ui = app.ui;
        view = new ScrollView(app);
        view.setFillViewport(true);
        view.setVerticalScrollBarEnabled(false);
        view.setBackgroundColor(Ui.BG);
        view.setClickable(true);
        body = ui.column();
        view.addView(body, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
    }

    /** «home», «cal», «add» — экраны с нижней панелью; null — без неё */
    public String tab() { return null; }

    protected abstract void fill();

    public void refresh() {
        body.removeAllViews();
        body.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(tab() != null ? 108 : 32));
        fill();
    }

    /** первый показ: блоки поднимаются по очереди */
    public void enter() {
        refresh();
        for (int i = 0; i < body.getChildCount() && i < 14; i++) rise(body.getChildAt(i), i * 40L);
    }

    protected void rise(View v, long delay) {
        float alpha = v.getAlpha();
        v.setAlpha(0);
        v.setTranslationY(ui.dp(22));
        v.animate().alpha(alpha).translationY(0).setStartDelay(delay).setDuration(300).setInterpolator(new DecelerateInterpolator()).start();
    }

    /** пришли данные из аккаунта */
    public void dataChanged() { refresh(); }

    protected Data data() { return app.store.data(); }

    protected LocalDate today() { return LocalDate.now(); }

    // ---------- общие куски ----------
    protected void header(String small, String title, View... buttons) {
        LinearLayout h = ui.row();
        LinearLayout t = ui.column();
        t.addView(ui.bold(small, 13, Ui.MUTE));
        ui.add(t, ui.head(title, 24, Ui.INK), 5);
        h.addView(t, ui.lp(0, Ui.WRAP, 1));
        for (View b : buttons) {
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) b.getLayoutParams();
            p.leftMargin = ui.dp(8);
            h.addView(b, p);
        }
        ui.add(body, h, 4).setPadding(ui.dp(4), 0, 0, ui.dp(8));
    }

    protected void backBar(String title) {
        LinearLayout h = ui.row();
        h.addView(ui.iconButton(kz.drakkkkon.podpiski.R.drawable.ic_back, "Назад", () -> app.back()));
        android.widget.TextView t = ui.bold(title, 13, Ui.MUTE);
        t.setGravity(android.view.Gravity.CENTER);
        h.addView(t, ui.lp(0, Ui.WRAP, 1));
        h.addView(new View(app), ui.lp(ui.dp(46), 1));
        ui.add(body, h, 0);
    }

    protected void section(String title, String right) {
        LinearLayout h = ui.row();
        h.addView(ui.heavy(title, 16, Ui.INK), ui.lp(0, Ui.WRAP, 1));
        h.addView(ui.bold(right, 13, Ui.MUTE));
        ui.add(body, h, 20).setPadding(ui.dp(4), 0, ui.dp(4), ui.dp(2));
    }

    protected Views.Avatar avatar(Sub s) {
        Catalog.Service c = s.service(app.catalog);
        String letter = c != null ? c.letter : s.name().isEmpty() ? "?" : s.name().substring(0, s.name().offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
        int color = Ui.color(!s.text("color").isEmpty() ? s.text("color") : c != null ? c.color : app.colorFor(s.name()), 0xff5a7bb0);
        Views.Avatar a = new Views.Avatar(app, letter, color);
        a.setContentDescription(s.name());
        android.graphics.Bitmap ready = app.icons.cached(s);
        if (ready != null) a.picture(ready, false);
        else app.icons.load(s, b -> a.picture(b, true));
        return a;
    }

    /** строка списка: картинка, название, подпись, цена */
    protected LinearLayout subRow(Sub s, View under, String priceNote, Runnable open) {
        LinearLayout r = ui.row();
        r.setBackground(ui.shape(Ui.CARD, 18, 0));
        r.setPadding(ui.dp(12), ui.dp(10), ui.dp(14), ui.dp(10));
        r.setMinimumHeight(ui.dp(62));
        r.addView(avatar(s), ui.lp(ui.dp(42), ui.dp(42)));
        LinearLayout mid = ui.column();
        mid.addView(Ui.oneLine(ui.bold(s.name(), 15, Ui.INK)));
        LinearLayout.LayoutParams p = ui.lp(Ui.WRAP, Ui.WRAP);
        p.topMargin = ui.dp(5);
        mid.addView(under, p);
        LinearLayout.LayoutParams m = ui.lp(0, Ui.WRAP, 1);
        m.leftMargin = ui.dp(12);
        m.rightMargin = ui.dp(8);
        r.addView(mid, m);
        LinearLayout price = ui.column();
        price.setGravity(android.view.Gravity.END);
        // ширина по содержимому: иначе колонка сжимается до подписи «в год»
        price.addView(Ui.oneLine(ui.headLight(Money.format(s.price(), s.currency()), 13, Ui.INK)), ui.lp(Ui.WRAP, Ui.WRAP));
        if (priceNote != null) {
            LinearLayout.LayoutParams n = ui.lp(Ui.WRAP, Ui.WRAP);
            n.topMargin = ui.dp(3);
            price.addView(ui.text(priceNote, 11, Ui.MUTE), n);
        }
        r.addView(price);
        ui.pressable(r, 18, open);
        return r;
    }
}
