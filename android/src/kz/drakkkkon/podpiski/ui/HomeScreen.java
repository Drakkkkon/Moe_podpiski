package kz.drakkkkon.podpiski.ui;

import android.animation.ValueAnimator;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import kz.drakkkkon.podpiski.MainActivity;
import kz.drakkkkon.podpiski.R;
import kz.drakkkkon.podpiski.core.Catalog;
import kz.drakkkkon.podpiski.core.Dates;
import kz.drakkkkon.podpiski.core.Money;
import kz.drakkkkon.podpiski.core.Sub;

import java.util.ArrayList;
import java.util.List;

public final class HomeScreen extends Screen {
    private boolean countUp;

    public HomeScreen(MainActivity app) { super(app); }

    @Override
    public String tab() { return "home"; }

    @Override
    public void enter() {
        countUp = true;
        super.enter();
        countUp = false;
    }

    @Override
    protected void fill() {
        header(Dates.MONTHS[today().getMonthValue() - 1] + " " + today().getYear(), "Подписки",
                ui.iconButton(R.drawable.ic_gear, "Настройки", () -> app.push(new SettingsScreen(app))),
                ui.iconButton(R.drawable.ic_user, "Аккаунт", () -> app.push(new AccountScreen(app))));
        List<Sub> list = data().active(today());
        double month = 0, year = 0;
        List<Views.Bar.Part> parts = new ArrayList<>();
        for (Sub s : list) {
            month += data().perMonth(s);
            year += data().perYear(s);
            Catalog.Service c = s.service(app.catalog);
            parts.add(new Views.Bar.Part((float) data().perMonth(s), Ui.color(!s.text("color").isEmpty() ? s.text("color") : c != null ? c.color : app.colorFor(s.name()), 0xff5a7bb0)));
        }
        hero(list.size(), month, year, parts);
        if (app.update != null) {
            TextView n = ui.note("Вышла новая версия " + app.update.optString("version") + ". Нажмите, чтобы скачать.");
            ui.pressable(n, 16, () -> app.browse(app.update.optString("url")));
            ui.add(body, n, 10);
        }
        cta();
        if (list.isEmpty()) {
            TextView e = ui.hint("Пока пусто. Найдите подписки автоматически или выберите одну из популярных — ссылка отмены добавится сама.");
            e.setGravity(Gravity.CENTER);
            ui.add(body, e, 20).setPadding(ui.dp(12), 0, ui.dp(12), 0);
            ui.add(body, PopularGrid.make(app, null, s -> app.openAdd(s)), 14);
        } else {
            section("Скоро спишется", "по дате");
            for (Sub s : list) {
                String soon = Dates.soon(s.next(today()), today());
                TextView under = soon.isEmpty() ? ui.bold(Dates.dayMonth(s.next(today())), 12.5f, Ui.MUTE) : ui.badge(soon, Ui.WARN, 0xff3a2a16);
                ui.add(body, subRow(s, under, s.yearly() ? "в год" : null, () -> app.push(new DetailScreen(app, s.id()))), 6);
            }
        }
        List<Sub> gone = data().cancelled();
        if (!gone.isEmpty()) {
            section("Отменённые", String.valueOf(gone.size()));
            for (Sub s : gone) {
                java.time.LocalDate d = Dates.parse(s.text("cancelled"));
                LinearLayout r = subRow(s, ui.bold(d == null ? "отменена" : "отменена " + Dates.dayMonth(d), 12.5f, Ui.MUTE), null,
                        () -> app.push(new DetailScreen(app, s.id())));
                r.setAlpha(.6f);
                ui.add(body, r, 6);
            }
        }
    }

    private void hero(int n, double month, double year, List<Views.Bar.Part> parts) {
        LinearLayout h = ui.panel(Ui.ACC, 28, 20);
        LinearLayout top = ui.row();
        top.addView(ui.bold("Каждый месяц", 13, Ui.AINK), ui.lp(0, Ui.WRAP, 1));
        top.addView(ui.bold(n + " " + Dates.plural(n, "подписка", "подписки", "подписок"), 13, Ui.AINK));
        h.addView(top);
        TextView big = ui.head(Money.format(month, "KZT"), 34, Ui.AINK);
        big.setMaxLines(1);
        big.setAutoSizeTextTypeUniformWithConfiguration(18, 34, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams p = ui.lp(Ui.MATCH, ui.dp(44));
        p.topMargin = ui.dp(10);
        h.addView(big, p);
        Views.Bar bar = new Views.Bar(app, parts);
        LinearLayout.LayoutParams b = ui.lp(Ui.MATCH, ui.dp(10));
        b.topMargin = ui.dp(10);
        h.addView(bar, b);
        LinearLayout bottom = ui.column();
        bottom.addView(ui.bold("За год " + whole(Money.format(year, "KZT")), 13, Ui.AINK));
        ui.add(bottom, ui.bold("Ещё спишется в этом месяце " + whole(Money.format(data().leftThisMonth(today()), "KZT")), 13, Ui.AINK), 6);
        ui.add(h, bottom, 12);
        ui.add(body, h, 4);
        if (countUp && month > 0) {
            double target = month;
            ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(800);
            a.setInterpolator(new DecelerateInterpolator(1.6f));
            a.addUpdateListener(v -> {
                float f = (float) v.getAnimatedValue();
                big.setText(Money.format(f >= 1 ? target : Math.round(target * f), "KZT"));
            });
            a.start();
            bar.grow();
        }
    }

    /** сумма не переносится посередине */
    private static String whole(String money) { return money.replace(' ', '\u00a0'); }

    private void cta() {
        LinearLayout c = ui.row();
        c.setBackground(ui.shape(0xff151a10, 22, 0xff4b5b2a));
        c.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        c.addView(ui.icon(R.drawable.ic_scan, Ui.ACC, 26));
        LinearLayout t = ui.column();
        t.addView(ui.bold("Найти подписки автоматически", 15, Ui.INK));
        ui.add(t, ui.text("По SMS и уведомлениям банка", 12.5f, Ui.MUTE), 5);
        LinearLayout.LayoutParams p = ui.lp(0, Ui.WRAP, 1);
        p.leftMargin = ui.dp(12);
        c.addView(t, p);
        ui.pressable(c, 22, () -> app.push(new ScanScreen(app)));
        ui.add(body, c, 14);
    }
}
