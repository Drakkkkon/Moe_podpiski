package kz.drakkkkon.podpiski.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;

import kz.drakkkkon.podpiski.MainActivity;
import kz.drakkkkon.podpiski.core.Money;
import kz.drakkkkon.podpiski.core.Sub;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class SettingsScreen extends Screen {
    private final Map<String, EditText> rates = new LinkedHashMap<>();

    public SettingsScreen(MainActivity app) { super(app); }

    @Override
    public void dataChanged() { /* не сбиваем вводимые курсы */ }

    @Override
    protected void fill() {
        rates.clear();
        backBar("Настройки");

        LinearLayout account = panel("Аккаунт", app.cloud.signedIn() ? app.cloud.email() : "Вход в общий аккаунт — подписки появятся и на сайте.");
        ui.add(account, ui.button("Аккаунт и синхронизация", Ui.PRIMARY, () -> app.push(new AccountScreen(app))), 12);

        LinearLayout money = panel("Курсы для итога", "Другие валюты пересчитываются в тенге. Курсы примерные — поменяйте на свои.");
        Set<String> used = new LinkedHashSet<>();
        for (Sub s : data().subs) if (!s.currency().equals("KZT")) used.add(s.currency());
        if (used.isEmpty()) {
            used.add("USD");
            used.add("EUR");
            used.add("RUB");
        }
        for (String c : used) {
            Double v = data().rates.get(c);
            EditText e = ui.input(v == null ? "" : Money.number(v).replace(" ", ""), "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            rates.put(c, e);
            ui.add(money, ui.labeled("1 " + c + " = … ₸", e), 10);
        }
        ui.add(money, ui.button("Сохранить курсы", Ui.OUTLINE, this::saveRates), 12);

        LinearLayout pictures = panel("Картинки", "Значки сервисов загружаются из интернета (App Store, Google, DuckDuckGo). Для поиска отправляется только название подписки.");
        Switch on = new Switch(app);
        on.setText("Загружать картинки");
        on.setTextColor(Ui.INK);
        on.setChecked(app.store.netImages());
        on.setOnCheckedChangeListener((v, checked) -> app.store.netImages(checked));
        ui.add(pictures, on, 12);

        boolean sms = app.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
        LinearLayout access = panel("Доступ к данным", "SMS: " + (sms ? "разрешено" : "не разрешено") + ". Уведомления банка: " + (app.hasNotifAccess() ? "включены" : "выключены") + ".");
        ui.add(access, ui.button("Доступ к уведомлениям", Ui.OUTLINE, app::openNotifSettings), 12);
        ui.add(access, ui.button("Настройки приложения", Ui.OUTLINE, app::openAppSettings), 8);

        android.widget.TextView v = ui.hint("Мое_подписки " + app.versionName());
        v.setGravity(android.view.Gravity.CENTER);
        ui.add(body, v, 18);
    }

    private LinearLayout panel(String title, String hint) {
        LinearLayout p = ui.panel(Ui.CARD, 22, 16);
        p.addView(ui.heavy(title, 15, Ui.INK));
        ui.add(p, ui.hint(hint), 8);
        ui.add(body, p, 10);
        return p;
    }

    private void saveRates() {
        for (Map.Entry<String, EditText> e : rates.entrySet()) {
            Double v = Money.parse(e.getValue().getText().toString());
            if (v == null || v <= 0) {
                app.toast("Проверьте курс " + e.getKey());
                return;
            }
        }
        for (Map.Entry<String, EditText> e : rates.entrySet()) data().rates.put(e.getKey(), Money.parse(e.getValue().getText().toString()));
        data().ratesUpdated = System.currentTimeMillis();
        app.store.save();
        app.hideKeyboard();
        app.toast("Курсы сохранены");
    }
}
