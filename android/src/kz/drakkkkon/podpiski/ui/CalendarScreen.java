package kz.drakkkkon.podpiski.ui;

import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import kz.drakkkkon.podpiski.MainActivity;
import kz.drakkkkon.podpiski.R;
import kz.drakkkkon.podpiski.core.Catalog;
import kz.drakkkkon.podpiski.core.Dates;
import kz.drakkkkon.podpiski.core.Money;
import kz.drakkkkon.podpiski.core.Sub;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CalendarScreen extends Screen {
    private YearMonth month = YearMonth.now();
    private LinearLayout card;

    public CalendarScreen(MainActivity app) { super(app); }

    @Override
    public String tab() { return "cal"; }

    private static final class Charge {
        final Sub sub; final LocalDate day;
        Charge(Sub sub, LocalDate day) { this.sub = sub; this.day = day; }
    }

    @Override
    protected void fill() {
        LocalDate today = today();
        YearMonth now = YearMonth.from(today);
        List<Charge> items = new ArrayList<>();
        double total = 0;
        for (Sub s : data().active(today)) {
            LocalDate d = Dates.in(s.anchor(today), s.start(), s.yearly(), month);
            if (d == null) continue;
            items.add(new Charge(s, d));
            // в текущем месяце — только то, что ещё впереди
            if (!month.equals(now) || !d.isBefore(today)) total += data().toTenge(s.price(), s.currency());
        }
        Collections.sort(items, (a, b) -> a.day.compareTo(b.day));
        String title = month.equals(now) ? "Осталось списать в этом месяце" : month.isAfter(now) ? "Спишется за месяц" : "Списания за месяц";
        header(title, Money.format(total, "KZT"));

        card = ui.panel(Ui.CARD, 26, 10);
        LinearLayout head = ui.row();
        head.addView(arrow(R.drawable.ic_back, "Предыдущий месяц", -1));
        TextView name = ui.heavy(Dates.MONTHS[month.getMonthValue() - 1] + " " + month.getYear(), 15, Ui.INK);
        name.setGravity(Gravity.CENTER);
        head.addView(name, ui.lp(0, Ui.WRAP, 1));
        head.addView(arrow(R.drawable.ic_next, "Следующий месяц", 1));
        card.addView(head);

        LinearLayout week = ui.row();
        for (String w : new String[]{"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"}) {
            TextView t = ui.bold(w, 11, Ui.MUTE);
            t.setGravity(Gravity.CENTER);
            week.addView(t, ui.lp(0, Ui.WRAP, 1));
        }
        ui.add(card, week, 12);
        int first = month.atDay(1).getDayOfWeek().getValue() - 1;
        for (int cell = 0; cell < first + month.lengthOfMonth(); cell += 7) {
            LinearLayout r = ui.row();
            for (int i = 0; i < 7; i++) {
                int day = cell + i - first + 1;
                r.addView(day < 1 || day > month.lengthOfMonth() ? new View(app) : cell(month.atDay(day), today, items), ui.lp(0, ui.dp(44), 1));
            }
            ui.add(card, r, 3);
        }
        ui.add(body, card, 4);

        section(month.equals(now) ? "Списания в этом месяце" : "Списания", String.valueOf(items.size()));
        if (items.isEmpty()) ui.add(body, ui.hint("В этом месяце списаний нет."), 10).setPadding(ui.dp(4), 0, 0, 0);
        for (Charge ch : items) ui.add(body, subRow(ch.sub, ui.bold(Dates.dayMonth(ch.day), 12.5f, Ui.MUTE), null,
                () -> app.push(new DetailScreen(app, ch.sub.id()))), 6);
        swipe(card);
    }

    private View cell(LocalDate d, LocalDate today, List<Charge> items) {
        boolean isToday = d.equals(today);
        LinearLayout c = ui.column();
        c.setGravity(Gravity.CENTER);
        if (isToday) c.setBackground(ui.shape(Ui.ACC, 14, 0));
        c.addView(ui.bold(String.valueOf(d.getDayOfMonth()), 14, isToday ? Ui.AINK : d.isBefore(today) ? 0xff5d6570 : Ui.INK), ui.lp(Ui.WRAP, Ui.WRAP));
        LinearLayout dots = ui.row();
        int n = 0;
        for (Charge ch : items) {
            if (!ch.day.equals(d) || n++ >= 3) continue;
            Catalog.Service s = ch.sub.service(app.catalog);
            View dot = new View(app);
            dot.setBackground(ui.shape(isToday ? Ui.AINK : Ui.color(!ch.sub.text("color").isEmpty() ? ch.sub.text("color") : s != null ? s.color : app.colorFor(ch.sub.name()), Ui.ACC), 3, 0));
            LinearLayout.LayoutParams p = ui.lp(ui.dp(6), ui.dp(6));
            p.leftMargin = p.rightMargin = ui.dp(1);
            dots.addView(dot, p);
        }
        LinearLayout.LayoutParams p = ui.lp(Ui.WRAP, ui.dp(6));
        p.topMargin = ui.dp(4);
        c.addView(dots, p);
        return c;
    }

    private View arrow(int icon, String label, int step) {
        View b = ui.iconButton(icon, label, () -> move(step));
        b.setLayoutParams(ui.lp(ui.dp(44), ui.dp(44)));
        return b;
    }

    private void move(int step) {
        month = month.plusMonths(step);
        refresh();
        card.setTranslationX(step * ui.dp(70));
        card.setAlpha(0);
        card.animate().translationX(0).alpha(1).setDuration(250).setInterpolator(new DecelerateInterpolator()).start();
    }

    /** листание месяца пальцем */
    private void swipe(View v) {
        float[] from = new float[2];
        v.setOnTouchListener((x, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                from[0] = e.getX();
                from[1] = e.getY();
            } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                if (Math.abs(e.getX() - from[0]) > ui.dp(16)) x.getParent().requestDisallowInterceptTouchEvent(true);
            } else if (e.getAction() == MotionEvent.ACTION_UP) {
                float dx = e.getX() - from[0], dy = e.getY() - from[1];
                if (Math.abs(dx) > ui.dp(60) && Math.abs(dx) > Math.abs(dy)) move(dx < 0 ? 1 : -1);
            }
            return true;
        });
    }
}
