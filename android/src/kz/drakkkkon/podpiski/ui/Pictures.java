package kz.drakkkkon.podpiski.ui;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import kz.drakkkkon.podpiski.MainActivity;

import java.util.function.Consumer;

/** Выбор картинки: из интернета, из галереи или снова автоматически. */
final class Pictures {
    private Pictures() {}

    /** chosen получает адрес картинки из интернета, пустую строку («автоматически») или null (взята из галереи) */
    static void choose(MainActivity app, String id, String name, Consumer<String> chosen) {
        String[] items = {"Найти в интернете", "Взять из галереи", "Подобрать автоматически"};
        new AlertDialog.Builder(app).setTitle("Картинка").setItems(items, (d, i) -> {
            if (i == 0) search(app, id, name, chosen);
            else if (i == 1) app.pickPicture(id, () -> chosen.accept(null));
            else {
                app.icons.removeOwn(id);
                chosen.accept("");
            }
        }).show();
    }

    private static void search(MainActivity app, String id, String name, Consumer<String> chosen) {
        Ui ui = app.ui;
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(4));
        EditText q = ui.input(name, "Название сервиса", InputType.TYPE_CLASS_TEXT);
        ui.add(box, q, 0);
        TextView find = ui.button("Искать", Ui.OUTLINE, () -> {});
        ui.add(box, find, 8);
        LinearLayout list = ui.column();
        ui.add(box, list, 8);
        ScrollView scroll = new ScrollView(app);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Картинка из интернета").setView(scroll).setNegativeButton("Закрыть", null).create();
        Runnable run = () -> {
            String term = q.getText().toString().trim();
            if (term.isEmpty()) return;
            list.removeAllViews();
            if (!app.store.netImages()) {
                list.addView(ui.hint("Загрузка картинок выключена. Включите её в настройках."));
                return;
            }
            list.addView(ui.hint("Ищу…"));
            app.icons.search(term, (results, failed) -> {
                list.removeAllViews();
                if (results.isEmpty()) {
                    list.addView(ui.hint(failed ? "Не получилось: проверьте интернет." : "Ничего не нашлось. Попробуйте название по-английски."));
                    return;
                }
                for (String[] r : results) {
                    LinearLayout row = ui.row();
                    row.setPadding(ui.dp(4), ui.dp(7), ui.dp(4), ui.dp(7));
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    Views.Avatar a = new Views.Avatar(app, "…", Ui.CARD2);
                    app.icons.load(r[1], b -> a.picture(b, true));
                    row.addView(a, ui.lp(ui.dp(44), ui.dp(44)));
                    LinearLayout.LayoutParams p = ui.lp(0, Ui.WRAP, 1);
                    p.leftMargin = ui.dp(12);
                    row.addView(ui.bold(r[0], 14, Ui.INK), p);
                    ui.pressable(row, 14, () -> {
                        dialog.dismiss();
                        app.icons.removeOwn(id);
                        chosen.accept(r[1]);
                    });
                    ui.add(list, row, 2);
                }
            });
        };
        find.setOnClickListener(v -> run.run());
        dialog.show();
        run.run();
    }
}
