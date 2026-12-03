package kz.drakkkkon.podpiski.ui;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import kz.drakkkkon.podpiski.MainActivity;
import kz.drakkkkon.podpiski.R;
import kz.drakkkkon.podpiski.core.Catalog;
import kz.drakkkkon.podpiski.core.Dates;
import kz.drakkkkon.podpiski.core.Links;
import kz.drakkkkon.podpiski.core.Money;
import kz.drakkkkon.podpiski.core.Sub;

import java.net.URLEncoder;
import java.time.LocalDate;

public final class DetailScreen extends Screen {
    private final String id;

    public DetailScreen(MainActivity app, String id) {
        super(app);
        this.id = id;
    }

    @Override
    protected void fill() {
        backBar("Подписка");
        Sub s = data().byId(id);
        if (s == null) {
            ui.add(body, ui.hint("Эта подписка уже удалена."), 24);
            return;
        }
        LinearLayout center = ui.column();
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        Views.Avatar a = avatar(s);
        ui.pressable(a, 24, () -> picture(s.name()));
        center.addView(a, ui.lp(ui.dp(84), ui.dp(84)));
        TextView change = ui.bold("изменить картинку", 11.5f, Ui.MUTE);
        ui.pressable(change, 8, () -> picture(s.name()));
        LinearLayout.LayoutParams c = ui.lp(Ui.WRAP, Ui.WRAP);
        c.topMargin = ui.dp(6);
        center.addView(change, c);
        TextView name = ui.head(s.name(), 22, Ui.INK);
        name.setGravity(Gravity.CENTER);
        ui.add(center, name, 8);
        TextView price = ui.bold(Money.format(s.price(), s.currency()) + (s.yearly() ? " в год" : " в месяц"), 14, Ui.ACC);
        price.setBackground(ui.shape(Ui.CARD2, 99, 0));
        price.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8));
        LinearLayout.LayoutParams p = ui.lp(Ui.WRAP, Ui.WRAP);
        p.topMargin = ui.dp(10);
        center.addView(price, p);
        ui.add(body, center, 12);

        LocalDate gone = Dates.parse(s.text("cancelled")), start = s.start();
        tiles(tile(R.drawable.ic_cal, s.cancelled() ? "Отменена" : "Следующее списание", s.cancelled() ? gone == null ? "—" : Dates.full(gone) : Dates.full(s.next(today()))),
                tile(R.drawable.ic_card, "Оплата", s.text("pay").isEmpty() ? "Карта" : s.text("pay")), 18);
        tiles(tile(R.drawable.ic_clock, "Начало", start == null ? "—" : Dates.full(start)),
                tile(R.drawable.ic_check, "За год", Money.format(s.yearly() ? s.price() : s.price() * 12, s.currency())), 8);
        if (s.priceChanged() > 0) ui.add(body, ui.note("Цена менялась: раньше списывали " + Money.format(s.priceChanged(), s.currency()) + "."), 10);

        String url = s.cancelUrl(app.catalog);
        LinearLayout steps = ui.panel(Ui.CARD, 22, 16);
        steps.addView(ui.heavy("Как отменить", 15, Ui.INK));
        step(steps, 1, url.isEmpty() ? "Откройте поиск и найдите официальную инструкцию сервиса" : "Откройте страницу управления подпиской и войдите в аккаунт");
        step(steps, 2, "Нажмите «Отменить подписку» и подтвердите");
        step(steps, 3, "Вернитесь сюда и нажмите «Я уже отменил»");
        ui.add(body, steps, 10);
        Catalog.Service service = s.service(app.catalog);
        String note = !s.text("note").isEmpty() ? s.text("note") : service != null ? service.note : "";
        if (!note.isEmpty()) ui.add(body, ui.note(note), 10);

        if (!s.cancelled()) {
            if (!url.isEmpty()) ui.add(body, ui.button("Отменить на " + Links.host(url) + "  ↗", Ui.PRIMARY, () -> app.browse(url)), 16);
            else ui.add(body, ui.button("Найти, как отменить  ↗", Ui.PRIMARY, () -> app.browse(search(s.name()))), 16);
            ui.add(body, ui.button("Я уже отменил", Ui.OUTLINE, () -> mark(true)), 8);
        } else ui.add(body, ui.button("Вернуть в список", Ui.OUTLINE, () -> mark(false)), 16);
        ui.add(body, ui.button("Изменить", Ui.OUTLINE, () -> app.push(new EditScreen(app, id))), 8);
        ui.add(body, ui.button("Удалить из приложения", Ui.DANGER, this::remove), 8);
    }

    private static String search(String name) {
        try {
            return "https://www.google.com/search?q=" + URLEncoder.encode("как отменить подписку " + name, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private void picture(String name) {
        Pictures.choose(app, id, name, url -> {
            Sub s = data().byId(id);
            if (s == null) return;
            if (url != null) {
                Sub n = s.copy().set("icon", url.isEmpty() ? null : url).set("u", System.currentTimeMillis());
                data().put(n);
                app.store.save();
            }
            app.refresh();
        });
    }

    private void mark(boolean cancel) {
        Sub s = data().byId(id);
        if (s == null) return;
        data().put(s.copy().set("cancelled", cancel ? today().toString() : null).set("u", System.currentTimeMillis()));
        app.store.save();
        if (cancel) app.celebrate("Отмечено как отменённая");
        refresh();
    }

    private void remove() {
        Sub s = data().byId(id);
        if (s == null) return;
        new AlertDialog.Builder(app).setMessage("Удалить «" + s.name() + "» из приложения? Это не отменяет саму подписку.")
                .setNegativeButton("Оставить", null)
                .setPositiveButton("Удалить", (d, w) -> {
                    data().remove(id, System.currentTimeMillis());
                    app.icons.removeOwn(id);
                    app.store.save();
                    app.back();
                }).show();
    }

    private LinearLayout tile(int icon, String key, String value) {
        LinearLayout t = ui.panel(Ui.CARD, 20, 14);
        t.addView(ui.icon(icon, Ui.ACC, 20));
        ui.add(t, ui.bold(key, 12, Ui.MUTE), 8);
        ui.add(t, ui.heavy(value, 15, Ui.INK), 6);
        return t;
    }

    private void tiles(LinearLayout a, LinearLayout b, int top) {
        LinearLayout r = new LinearLayout(app);
        r.addView(a, ui.lp(0, Ui.MATCH, 1));
        LinearLayout.LayoutParams p = ui.lp(0, Ui.MATCH, 1);
        p.leftMargin = ui.dp(8);
        r.addView(b, p);
        ui.add(body, r, top);
    }

    private void step(LinearLayout parent, int n, String text) {
        LinearLayout r = ui.row();
        TextView num = ui.heavy(String.valueOf(n), 12, Ui.INK);
        num.setGravity(Gravity.CENTER);
        num.setBackground(ui.shape(Ui.CARD2, 10, Ui.LINE));
        r.addView(num, ui.lp(ui.dp(28), ui.dp(28)));
        LinearLayout.LayoutParams p = ui.lp(0, Ui.WRAP, 1);
        p.leftMargin = ui.dp(12);
        r.addView(ui.text(text, 14, Ui.INK), p);
        ui.add(parent, r, 12);
    }
}
