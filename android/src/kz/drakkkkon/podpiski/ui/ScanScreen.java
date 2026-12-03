package kz.drakkkkon.podpiski.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import kz.drakkkkon.podpiski.MainActivity;
import kz.drakkkkon.podpiski.NotifService;
import kz.drakkkkon.podpiski.core.Catalog;
import kz.drakkkkon.podpiski.core.Dates;
import kz.drakkkkon.podpiski.core.Detector;
import kz.drakkkkon.podpiski.core.Money;
import kz.drakkkkon.podpiski.core.Sub;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;

/** Автопоиск подписок по SMS, уведомлениям банка и вставленному тексту. */
public final class ScanScreen extends Screen {
    private static final class Pick {
        Detector.Found found;
        boolean selected, exists;
        LocalDate cancelledAt;
    }

    private List<Pick> results;
    private int read;
    private boolean searching;
    private String message, pasted = "";
    private boolean smsRefused;
    private EditText paste;

    public ScanScreen(MainActivity app) { super(app); }

    @Override
    public void dataChanged() { /* результаты поиска не сбиваем */ }

    @Override
    public void refresh() {
        if (paste != null) pasted = paste.getText().toString();
        paste = null;
        super.refresh();
    }

    @Override
    protected void fill() {
        backBar("Автопоиск");
        if (searching) {
            LinearLayout box = ui.column();
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.addView(new Views.Radar(app), ui.lp(ui.dp(180), ui.dp(180)));
            TextView t = ui.heavy("Читаю сообщения…", 16, Ui.INK);
            t.setGravity(Gravity.CENTER);
            ui.add(box, t, 18);
            ui.add(body, box, 70);
        } else if (results != null) showResults();
        else showStart();
    }

    private void showStart() {
        LinearLayout how = ui.panel(Ui.CARD, 22, 16);
        how.addView(ui.heavy("Как это работает", 15, Ui.INK));
        ui.add(how, ui.hint("Приложение читает сообщения банка прямо на телефоне, находит списания и показывает название, цену и дату первого списания. Тексты сообщений никуда не отправляются."), 10);
        ui.add(body, how, 12);
        ui.add(body, ui.button("Прочитать SMS из банка", Ui.PRIMARY, this::sms), 14);
        boolean access = app.hasNotifAccess();
        ui.add(body, ui.button(access ? "Искать в уведомлениях банка" : "Включить чтение уведомлений банка", Ui.OUTLINE, () -> {
            if (app.hasNotifAccess()) run(() -> notifications());
            else {
                message = "Включите «Мое_подписки» в списке и вернитесь. Учитываются только уведомления, которые придут после включения.";
                refresh();
                app.openNotifSettings();
            }
        }), 8);
        if (smsRefused) ui.add(body, ui.button("Открыть настройки приложения", Ui.OUTLINE, app::openAppSettings), 8);
        if (message != null) ui.add(body, ui.note(message), 10);
        ui.add(body, ui.hint("Если телефон пишет «Настройка с ограниченным доступом»: настройки приложения → ⋮ → «Разрешить ограниченные настройки»."), 10);
        paste = ui.input(pasted, "Покупка: 4 490,00 ₸. NETFLIX.COM. Доступно: …",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        paste.setMinLines(5);
        paste.setMaxLines(9);
        ui.add(body, ui.labeled("Или вставьте текст SMS / выписки (каждое сообщение с новой строки)", paste), 18);
        ui.add(body, ui.button("Найти в этом тексте", Ui.OUTLINE, () -> {
            String text = paste.getText().toString();
            if (text.trim().length() < 10) {
                app.toast("Вставьте текст сообщений");
                return;
            }
            app.hideKeyboard();
            run(() -> detector().fromText(text, LocalDate.now()));
        }), 8);
    }

    private Detector detector() { return new Detector(app.catalog, ZoneId.systemDefault()); }

    private void sms() {
        if (app.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            app.requestSms(this);
            return;
        }
        boolean withNotifs = app.hasNotifAccess();
        run(() -> {
            List<Detector.Message> all = inbox();
            if (withNotifs) all.addAll(notifications());
            return all;
        });
    }

    /** ответ на запрос разрешения */
    public void smsAnswer(boolean granted) {
        if (granted) {
            smsRefused = false;
            message = null;
            sms();
        } else {
            smsRefused = true;
            message = "Без доступа к SMS автопоиск по ним не работает. Можно вставить текст вручную или разрешить доступ в настройках.";
            refresh();
        }
    }

    /** входящие SMS за 400 дней, где есть сумма денег (фоновый поток) */
    private List<Detector.Message> inbox() {
        List<Detector.Message> out = new ArrayList<>();
        long since = System.currentTimeMillis() - 400L * 86400000L;
        try (Cursor c = app.getContentResolver().query(Uri.parse("content://sms/inbox"), new String[]{"body", "date"},
                "date>?", new String[]{String.valueOf(since)}, "date DESC")) {
            if (c == null) throw new IllegalStateException("телефон не отдал список SMS");
            while (c.moveToNext() && out.size() < 4000) {
                String body = c.getString(0);
                if (body == null || body.length() > 600 || !NotifService.MONEY.matcher(body).find()) continue;
                out.add(new Detector.Message(body, c.getLong(1)));
            }
        }
        return out;
    }

    private List<Detector.Message> notifications() {
        List<Detector.Message> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(NotifService.read(app));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Detector.Message(o.getString("t"), o.getLong("d")));
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    private void run(Callable<List<Detector.Message>> source) {
        if (searching) return;
        searching = true;
        message = null;
        refresh();
        long began = System.currentTimeMillis();
        app.background(() -> {
            List<Detector.Found> found = null;
            int count = 0;
            String error = null;
            try {
                List<Detector.Message> messages = source.call();
                count = messages.size();
                found = detector().find(messages);
            } catch (Exception e) {
                error = "Не удалось прочитать сообщения: " + e.getMessage();
            }
            List<Detector.Found> f = found;
            int n = count;
            String err = error;
            // радар не должен мигнуть и пропасть
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                searching = false;
                if (err != null) message = err;
                else show(f, n);
                refresh();
                for (int i = 0; i < body.getChildCount() && i < 14; i++) rise(body.getChildAt(i), i * 40L);
            }, Math.max(0, 900 - (System.currentTimeMillis() - began)));
        });
    }

    private void show(List<Detector.Found> found, int count) {
        read = count;
        results = new ArrayList<>();
        for (Detector.Found f : found) {
            Pick p = new Pick();
            p.found = f;
            for (Sub s : data().subs) {
                Catalog.Service c = s.service(app.catalog);
                boolean same = !f.catalogId.isEmpty() && c != null && c.id.equals(f.catalogId)
                        || s.name().toLowerCase(Locale.ROOT).equals(f.name.toLowerCase(Locale.ROOT));
                if (!same) continue;
                if (!s.cancelled()) p.exists = true;
                else {
                    LocalDate d = Dates.parse(s.text("cancelled"));
                    if (d != null && (p.cancelledAt == null || d.isAfter(p.cancelledAt))) p.cancelledAt = d;
                }
            }
            p.selected = !p.exists && p.cancelledAt == null && (f.sure || !f.catalogId.isEmpty());
            results.add(p);
        }
    }

    private int selected() {
        int n = 0;
        for (Pick p : results) if (p.selected) n++;
        return n;
    }

    private void showResults() {
        section("Найдено: " + results.size(), "прочитано " + read + " " + Dates.plural(read, "сообщение", "сообщения", "сообщений"));
        if (results.isEmpty()) ui.add(body, ui.hint("Подписок не нашлось. Покупки через Google Play или Apple банк показывает общим названием — их можно добавить вручную."), 10);
        for (Pick p : results) {
            Detector.Found f = p.found;
            Sub s = toSub(p, "preview-" + f.name);
            LinearLayout under = ui.column();
            under.addView(ui.bold("с " + Dates.full(f.start) + " · " + f.count + " " + Dates.plural(f.count, "списание", "списания", "списаний"), 12, Ui.MUTE), ui.lp(Ui.WRAP, Ui.WRAP));
            boolean after = p.cancelledAt != null && f.last.isAfter(p.cancelledAt);
            TextView badge = p.exists ? ui.badge("уже в списке", Ui.MUTE, Ui.CARD2)
                    : after ? ui.badge("списали после отмены!", Ui.BAD, 0xff3a1c1c)
                    : p.cancelledAt != null ? ui.badge("раньше отменяли", Ui.MUTE, Ui.CARD2)
                    : f.sure ? ui.badge("точно подписка", Ui.ACC, 0xff26331a) : ui.badge("похоже на подписку", Ui.WARN, 0xff3a2a16);
            LinearLayout.LayoutParams bp = ui.lp(Ui.WRAP, Ui.WRAP);
            bp.topMargin = ui.dp(5);
            under.addView(badge, bp);
            LinearLayout row = subRow(s, under, f.period.equals("year") ? "в год" : "в месяц", () -> {
                if (p.exists) return;
                p.selected = !p.selected;
                refresh();
            });
            TextView box = ui.heavy(p.selected ? "✓" : "", 14, Ui.AINK);
            box.setGravity(Gravity.CENTER);
            box.setBackground(ui.shape(p.selected ? Ui.ACC : 0, 7, p.selected ? 0 : Ui.MUTE));
            LinearLayout.LayoutParams cp = ui.lp(ui.dp(24), ui.dp(24));
            cp.rightMargin = ui.dp(10);
            row.addView(box, 0, cp);
            row.setSelected(p.selected);
            if (p.exists) row.setAlpha(.55f);
            ui.add(body, row, 6);
        }
        int n = selected();
        TextView add = ui.button("Добавить выбранные (" + n + ")", Ui.PRIMARY, this::addSelected);
        add.setEnabled(n > 0);
        add.setAlpha(n > 0 ? 1 : .45f);
        ui.add(body, add, 14);
        ui.add(body, ui.button("Искать заново", Ui.OUTLINE, () -> {
            results = null;
            refresh();
        }), 8);
    }

    private Sub toSub(Pick p, String id) {
        Detector.Found f = p.found;
        Catalog.Service c = app.catalog.byId(f.catalogId);
        Sub s = new Sub(new JSONObject()).set("id", id).set("name", f.name).set("price", f.price).set("currency", f.currency)
                .set("period", f.period).set("anchor", f.last.toString()).set("start", f.start.toString()).set("pay", "Карта")
                .set("cancel", c == null ? "" : c.cancel).set("note", c == null ? "" : c.note).set("source", "auto")
                .set("color", c == null ? app.colorFor(f.name) : c.color)
                .set("letter", c == null ? f.name.substring(0, 1).toUpperCase(java.util.Locale.ROOT) : c.letter);
        if (c != null) s.set("catalogId", c.id);
        if (f.priceChanged > 0) s.set("priceChanged", f.priceChanged);
        return s;
    }

    private void addSelected() {
        int n = 0;
        for (Pick p : results) {
            if (!p.selected || p.exists) continue;
            data().put(toSub(p, UUID.randomUUID().toString().replace("-", "").substring(0, 14)).set("u", System.currentTimeMillis()));
            n++;
        }
        if (n == 0) return;
        app.store.save();
        app.celebrate("Добавлено: " + n);
        app.tab("home");
    }
}
