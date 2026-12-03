package kz.drakkkkon.podpiski.ui;

import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import kz.drakkkkon.podpiski.MainActivity;
import kz.drakkkkon.podpiski.core.Catalog;
import kz.drakkkkon.podpiski.core.Sub;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.function.Consumer;

/** Десять популярных сервисов с картинками: одно нажатие — название и ссылка отмены подставлены. */
final class PopularGrid {
    private PopularGrid() {}

    static LinearLayout make(MainActivity app, String selected, Consumer<Catalog.Service> pick) {
        Ui ui = app.ui;
        LinearLayout grid = ui.column();
        List<Catalog.Service> all = app.catalog.popular();
        LinearLayout row = null;
        for (int i = 0; i < all.size(); i++) {
            if (i % 5 == 0) {
                row = ui.row();
                ui.add(grid, row, i == 0 ? 0 : 6);
            }
            Catalog.Service s = all.get(i);
            LinearLayout chip = ui.column();
            chip.setGravity(Gravity.CENTER_HORIZONTAL);
            chip.setPadding(ui.dp(2), ui.dp(10), ui.dp(2), ui.dp(10));
            chip.setBackground(ui.shape(Ui.CARD, 18, s.id.equals(selected) ? Ui.ACC : Ui.LINE));
            try {
                Sub sample = new Sub(new JSONObject().put("id", "popular-" + s.id).put("name", s.name).put("catalogId", s.id));
                Views.Avatar a = new Views.Avatar(app, s.letter, Ui.color(s.color, 0xff5a7bb0));
                android.graphics.Bitmap ready = app.icons.cached(sample);
                if (ready != null) a.picture(ready, false);
                else app.icons.load(sample, b -> a.picture(b, true));
                chip.addView(a, ui.lp(ui.dp(38), ui.dp(38)));
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
            TextView name = Ui.oneLine(ui.bold(s.name.split(" ")[0], 10.5f, Ui.INK));
            name.setGravity(Gravity.CENTER);
            ui.add(chip, name, 7);
            chip.setContentDescription(s.name);
            ui.pressable(chip, 18, () -> pick.accept(s));
            LinearLayout.LayoutParams p = ui.lp(0, Ui.WRAP, 1);
            if (i % 5 > 0) p.leftMargin = ui.dp(6);
            row.addView(chip, p);
        }
        return grid;
    }
}
