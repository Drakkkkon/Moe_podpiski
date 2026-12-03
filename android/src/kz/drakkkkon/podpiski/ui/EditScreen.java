package kz.drakkkkon.podpiski.ui;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import kz.drakkkkon.podpiski.MainActivity;
import kz.drakkkkon.podpiski.core.Catalog;
import kz.drakkkkon.podpiski.core.Dates;
import kz.drakkkkon.podpiski.core.Links;
import kz.drakkkkon.podpiski.core.Money;
import kz.drakkkkon.podpiski.core.Sub;

import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Consumer;

/** Новая подписка или правка существующей. */
public final class EditScreen extends Screen {
    private final String editId;
    private final String id;
    private String name = "", price = "", currency = "KZT", pay = "", cancel = "", autoCancel = "", catalogId = "", icon = "";
    private boolean yearly;
    private LocalDate next, start, shownNext;
    private EditText nameField, priceField, payField, cancelField;
    private TextView recognized;

    public EditScreen(MainActivity app, String editId) {
        super(app);
        this.editId = editId;
        this.id = editId != null ? editId : UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        Sub s = editId == null ? null : data().byId(editId);
        if (s == null) return;
        name = s.name();
        price = Money.number(s.price()).replace(" ", "");
        currency = s.currency();
        yearly = s.yearly();
        next = shownNext = s.next(today());
        start = s.start();
        pay = s.text("pay");
        cancel = s.text("cancel");
        catalogId = s.text("catalogId");
        icon = s.text("icon");
        // ссылка из каталога меняется вместе с названием, своя — остаётся
        Catalog.Service known = s.service(app.catalog);
        if (known != null && known.cancel.equals(cancel)) autoCancel = cancel;
    }

    /** новая подписка с выбранным популярным сервисом */
    public EditScreen preset(Catalog.Service s) {
        read();
        catalogId = s.id;
        name = s.name;
        if (cancel.isEmpty() || cancel.equals(autoCancel)) cancel = autoCancel = s.cancel;
        icon = "";
        return this;
    }

    @Override
    public String tab() { return editId == null ? "add" : null; }

    @Override
    public void dataChanged() { /* не сбиваем то, что человек вводит */ }

    @Override
    public void refresh() {
        read();
        super.refresh();
    }

    private void read() {
        if (nameField == null) return;
        name = nameField.getText().toString();
        price = priceField.getText().toString();
        pay = payField.getText().toString();
        cancel = cancelField.getText().toString();
    }

    @Override
    protected void fill() {
        if (editId == null) header("Вручную", "Новая подписка");
        else backBar("Изменить подписку");
        if (editId == null) ui.add(body, PopularGrid.make(app, catalogId, s -> {
            preset(s);
            nameField = null;      // поля уже перенесены в переменные, не перечитывать старые
            refresh();
        }), 6);

        LinearLayout pic = ui.row();
        Views.Avatar a = avatar(sample());
        pic.addView(a, ui.lp(ui.dp(52), ui.dp(52)));
        TextView change = ui.button("Выбрать картинку", Ui.OUTLINE, () -> Pictures.choose(app, id, nameField.getText().toString(), url -> {
            if (url != null) icon = url;
            app.refresh();
        }));
        LinearLayout.LayoutParams cp = ui.lp(0, Ui.WRAP, 1);
        cp.leftMargin = ui.dp(12);
        pic.addView(change, cp);
        ui.add(body, pic, 14);

        nameField = ui.input(name, "Например, Netflix", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        ui.add(body, ui.labeled("Название", nameField), 12);
        recognized = ui.bold("", 12, Ui.ACC);
        ui.add(body, recognized, 6);
        nameField.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { recognize(s.toString()); }
        });

        priceField = ui.input(price, "2 290", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        priceField.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789., "));
        pair(ui.labeled("Цена", priceField), ui.labeled("Валюта", picker(Money.SYMBOLS.get(currency) + " " + currency, this::pickCurrency)));

        pair(choice("Каждый месяц", !yearly, false), choice("Раз в год", yearly, true));
        pair(ui.labeled("Следующее списание", picker(next == null ? "выбрать" : Dates.full(next), () -> pickDate(next, d -> next = d))),
                ui.labeled("Дата начала", picker(start == null ? "не указана" : Dates.full(start), () -> pickDate(start, d -> start = d))));

        payField = ui.input(pay, "Карта, Google Play…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        ui.add(body, ui.labeled("Где оплачиваете", payField), 12);
        cancelField = ui.input(cancel, "https://…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        ui.add(body, ui.labeled("Ссылка для отмены", cancelField), 12);
        ui.add(body, ui.hint("Для известных сервисов ссылка подставляется сама. Оплачиваете через Google Play или App Store — отменять нужно там."), 8);
        ui.add(body, ui.button("Сохранить подписку", Ui.PRIMARY, this::save), 18);
        recognize(name);
    }

    private Sub sample() {
        Sub s = new Sub(new org.json.JSONObject()).set("id", id).set("name", name.isEmpty() ? "+" : name);
        return s.set("catalogId", serviceFor(name) == null ? null : serviceFor(name).id).set("icon", icon.isEmpty() ? null : icon);
    }

    /** сервис из каталога для введённого названия */
    private Catalog.Service serviceFor(String text) {
        Catalog.Service picked = app.catalog.byId(catalogId);
        if (picked != null && picked.name.equalsIgnoreCase(text.trim())) return picked;
        Catalog.Service m = app.catalog.match(text);
        return m != null ? m : picked != null && text.trim().equals(storedName()) ? picked : null;
    }

    private String storedName() {
        Sub s = editId == null ? null : data().byId(editId);
        return s == null ? null : s.name();
    }

    private void recognize(String text) {
        Catalog.Service s = serviceFor(text);
        String link = s == null ? "" : s.cancel;
        String current = cancelField.getText().toString();
        if (current.isEmpty() || current.equals(autoCancel)) {
            cancelField.setText(link);
            autoCancel = link;
        }
        recognized.setText(s == null ? "" : "Узнал: " + s.name + (s.cancel.isEmpty() ? "" : " — ссылка отмены добавлена"));
        recognized.setVisibility(s == null ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    private void pair(android.view.View a, android.view.View b) {
        LinearLayout r = new LinearLayout(app);
        r.setGravity(Gravity.BOTTOM);
        r.addView(a, ui.lp(0, Ui.WRAP, 1));
        LinearLayout.LayoutParams p = ui.lp(0, Ui.WRAP, 1);
        p.leftMargin = ui.dp(10);
        r.addView(b, p);
        ui.add(body, r, 12);
    }

    private TextView picker(String value, Runnable open) {
        TextView t = ui.bold(value, 14, Ui.INK);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(ui.dp(48));
        t.setPadding(ui.dp(16), ui.dp(10), ui.dp(12), ui.dp(10));
        t.setBackground(ui.shape(Ui.CARD, 16, Ui.LINE));
        ui.pressable(t, 16, open);
        return t;
    }

    private TextView choice(String label, boolean on, boolean value) {
        TextView t = ui.heavy(label, 13, on ? Ui.AINK : Ui.MUTE);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(ui.dp(46));
        t.setBackground(ui.shape(on ? Ui.ACC : Ui.CARD, 16, on ? 0 : Ui.LINE));
        ui.pressable(t, 16, () -> {
            yearly = value;
            refresh();
        });
        return t;
    }

    private void pickCurrency() {
        String[] codes = Money.SYMBOLS.keySet().toArray(new String[0]);
        String[] labels = new String[codes.length];
        for (int i = 0; i < codes.length; i++) labels[i] = Money.SYMBOLS.get(codes[i]) + "  " + codes[i];
        new AlertDialog.Builder(app).setTitle("Валюта").setItems(labels, (d, i) -> {
            currency = codes[i];
            refresh();
        }).show();
    }

    private void pickDate(LocalDate current, Consumer<LocalDate> set) {
        LocalDate d = current != null ? current : today();
        new DatePickerDialog(app, (v, y, m, day) -> {
            set.accept(LocalDate.of(y, m + 1, day));
            refresh();
        }, d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth()).show();
    }

    private void save() {
        read();
        Double value = Money.parse(price);
        if (name.trim().isEmpty()) {
            app.toast("Введите название");
            return;
        }
        if (value == null || value <= 0 || value > 1e12) {
            app.toast("Введите цену");
            return;
        }
        if (next == null) {
            app.toast("Укажите дату следующего списания");
            return;
        }
        String link = Links.safe(cancel);
        if (!cancel.trim().isEmpty() && link.isEmpty()) {
            app.toast("Ссылка записана неправильно");
            return;
        }
        Sub old = editId == null ? null : data().byId(editId);
        Sub s = old != null ? old.copy() : new Sub(new org.json.JSONObject()).set("id", id).set("source", "manual");
        Catalog.Service service = serviceFor(name);
        // если дату не меняли, сохраняем прежнюю точку отсчёта (31-е число не превращается в 28-е)
        if (old == null || !next.equals(shownNext) || yearly != old.yearly() || old.text("anchor").isEmpty()) s.set("anchor", next.toString());
        s.set("name", name.trim()).set("price", value).set("currency", currency).set("period", yearly ? "year" : "month")
                .set("start", start == null ? "" : start.toString()).set("pay", pay.trim()).set("cancel", link)
                .set("catalogId", service == null ? null : service.id).set("icon", icon.isEmpty() ? null : icon)
                .set("color", service != null ? service.color : app.colorFor(name.trim()))
                .set("letter", service != null ? service.letter : name.trim().substring(0, name.trim().offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT))
                .set("note", service != null ? service.note : "").set("u", System.currentTimeMillis());
        data().put(s);
        app.store.save();
        app.hideKeyboard();
        app.toast("Сохранено");
        if (editId == null) app.saved(id);
        else app.back();
    }
}
