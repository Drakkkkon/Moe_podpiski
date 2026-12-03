package kz.drakkkkon.podpiski;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import kz.drakkkkon.podpiski.core.Data;
import kz.drakkkkon.podpiski.core.Sub;
import kz.drakkkkon.podpiski.data.Net;
import kz.drakkkkon.podpiski.ui.*;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;

import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "ru-w393dp-h851dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AppTest {
    Fake net;
    ActivityController<MainActivity> controller;
    MainActivity app;

    @Before
    public void up() throws Exception {
        net = new Fake();
        net.catalog = new kz.drakkkkon.podpiski.core.Catalog(EngineTest.asset("catalog.json"));
        Net.transport = net;
    }

    @After
    public void down() {
        if (controller != null) controller.pause().stop().destroy();
    }

    void start() {
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        app = controller.get();
        settle();
    }

    /** дождаться фоновых потоков и доиграть анимации */
    void settle() {
        for (int i = 0; i < 12; i++) {
            try { Thread.sleep(25); } catch (InterruptedException e) { throw new AssertionError(e); }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));
        }
    }

    View root() { return app.findViewById(android.R.id.content); }

    static void walk(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) walk(((ViewGroup) v).getChildAt(i), out);
    }

    List<View> all(View from) {
        List<View> out = new ArrayList<>();
        walk(from, out);
        return out;
    }

    /** тексты текущего экрана */
    String screen() {
        StringBuilder b = new StringBuilder();
        for (View v : all(app.current().view)) if (v instanceof TextView && v.getVisibility() == View.VISIBLE) b.append(((TextView) v).getText()).append('\n');
        return b.toString();
    }

    void has(String s) { assertTrue("нет «" + s + "» на экране:\n" + screen(), screen().contains(s)); }

    View find(View from, String text) {
        for (View v : all(from)) {
            if (v instanceof TextView && !(v instanceof EditText) && ((TextView) v).getText().toString().startsWith(text)) return v;
            if (text.equals(v.getContentDescription())) return v;
        }
        return null;
    }

    void click(View from, String text) {
        View v = find(from, text);
        assertNotNull("нет кнопки «" + text + "»:\n" + screen(), v);
        while (v != null && !v.hasOnClickListeners()) v = v.getParent() instanceof View ? (View) v.getParent() : null;
        assertNotNull("не нажимается «" + text + "»", v);
        v.performClick();
        settle();
    }

    void click(String text) { click(root(), text); }
    void tap(String text) { click(app.current().view, text); }

    List<EditText> fields() {
        List<EditText> out = new ArrayList<>();
        for (View v : all(app.current().view)) if (v instanceof EditText) out.add((EditText) v);
        return out;
    }

    void shot(String name) throws Exception { shot(name, root()); }

    /** вёрстка: ни одно слово и ни одна цена не разорваны и не обрезаны */
    void layoutOk(View from) {
        for (View v : all(from)) {
            if (!(v instanceof TextView) || v instanceof EditText || !v.isShown()) continue;
            TextView t = (TextView) v;
            android.text.Layout l = t.getLayout();
            if (l == null) continue;
            String text = l.getText().toString();
            for (int i = 0; i + 1 < l.getLineCount(); i++) {
                int e = l.getLineEnd(i);
                if (e > 0 && e < text.length()) assertTrue("разорвано слово: " + t.getText(), " \n-—/.".indexOf(text.charAt(e - 1)) >= 0 || text.charAt(e) == ' ' || text.startsWith("http"));
            }
            if (text.matches("[\\d ]+(\\.\\d+)? [₸$€₽]")) {
                assertEquals("цена в две строки: " + text, 1, l.getLineCount());
                assertTrue("цена обрезана: " + text + " " + t.getWidth(), l.getPaint().measureText(text) <= t.getWidth() + 1);
            }
        }
    }

    void shot(String name, View v) throws Exception {
        settle();
        layoutOk(v);
        String dir = System.getProperty("shots", "");
        if (dir.isEmpty()) return;
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(Ui.BG);
        v.draw(c);
        new File(dir).mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    Data data() { return app.store.data(); }

    Sub add(String name, double price, String cur, String period, LocalDate anchor) throws Exception {
        Sub s = new Sub(new JSONObject()).set("id", "t" + data().subs.size()).set("name", name).set("price", price).set("currency", cur)
                .set("period", period).set("anchor", anchor.toString()).set("start", anchor.minusMonths(4).toString()).set("pay", "Карта").set("u", System.currentTimeMillis() - 100000);
        data().put(s);
        app.store.save();
        return s;
    }

    void demo() throws Exception {
        LocalDate t = LocalDate.now();
        add("Netflix", 4490, "KZT", "month", t.plusDays(1)).set("priceChanged", 3990);
        add("Spotify", 2290, "KZT", "month", t.plusDays(4));
        add("YouTube Premium", 5990, "KZT", "month", t.plusDays(11));
        add("ChatGPT Plus", 20, "USD", "month", t.plusDays(17));
        add("Яндекс Плюс", 1590, "KZT", "month", t.plusDays(20));
        add("Фитнес на Абая с очень длинным названием клуба", 180000, "KZT", "year", t.plusDays(40));
        app.store.save();
        app.refresh();
        settle();
    }

    @Test
    public void emptyAndPopularAdd() throws Exception {
        start();
        has("Пока пусто");
        shot("01-empty");
        tap("Netflix");
        assertTrue(app.current() instanceof EditScreen);
        has("Узнал: Netflix — ссылка отмены добавлена");
        assertEquals("Netflix", fields().get(0).getText().toString());
        assertEquals("https://www.netflix.com/cancelplan", fields().get(3).getText().toString());
        tap("Сохранить подписку");
        assertEquals("без цены не сохраняется", 0, data().subs.size());
        fields().get(1).setText("4 490");
        tap("Сохранить подписку");
        assertEquals("без даты не сохраняется", 0, data().subs.size());
        tap("выбрать");
        android.app.DatePickerDialog d = (android.app.DatePickerDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        settle();
        assertEquals("ввод не потерялся после выбора даты", "4 490", fields().get(1).getText().toString());
        shot("02-add");
        tap("Сохранить подписку");
        assertEquals(1, data().subs.size());
        Sub s = data().subs.get(0);
        assertEquals(4490, s.price(), 0);
        assertEquals("netflix", s.text("catalogId"));
        assertEquals("https://www.netflix.com/cancelplan", s.text("cancel"));
        assertEquals(LocalDate.now().toString(), s.text("anchor"));
        assertTrue(app.current() instanceof DetailScreen);
        has("Отменить на netflix.com");
        shot("03-detail");
        app.onBackPressed();
        settle();
        assertTrue(app.current() instanceof HomeScreen);
        has("4 490 ₸");
        // данные переживают перезапуск
        controller.pause().stop().destroy();
        start();
        assertEquals(1, data().subs.size());
    }

    @Test
    public void typingNameAddsLinkAndOwnLinkStays() throws Exception {
        start();
        click("Добавить");
        EditText name = fields().get(0), link = fields().get(3);
        name.setText("Spotify");
        assertEquals("https://www.spotify.com/account/", link.getText().toString());
        name.setText("Мой кружок");
        assertEquals("", link.getText().toString());
        link.setText("example.com/off");
        name.setText("Netflix");
        assertEquals("example.com/off", link.getText().toString());
        link.setText("javascript:alert(1)");
        fields().get(1).setText("100");
        tap("выбрать");
        ((android.app.DatePickerDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        settle();
        tap("Сохранить подписку");
        assertEquals(0, data().subs.size());
    }

    @Test
    public void mainScreens() throws Exception {
        start();
        demo();
        has("Скоро спишется");
        has("6 подписок");
        has("завтра");
        shot("04-home");
        app.current().view.scrollTo(0, 5000);
        shot("05-home-bottom");
        click("Календарь");
        has("Осталось списать в этом месяце");
        shot("06-calendar");
        tap("Следующий месяц");
        has("Спишется за месяц");
        tap("Предыдущий месяц");
        tap("Предыдущий месяц");
        has("Списания за месяц");
        click("Подписки");
        tap("Netflix");
        has("раньше списывали 3 990 ₸");
        shot("07-detail");
        tap("изменить картинку");
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        shadowOf(dialog).clickOnItem(0);
        settle();
        AlertDialog search = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotSame(dialog, search);
        View box = search.getWindow().getDecorView();
        assertNotNull("результаты поиска картинок", find(box, "Disney+"));
        click(box, "Disney+");
        assertTrue(data().byId("t0").text("icon").startsWith("https://"));
        tap("Я уже отменил");
        assertTrue(data().byId("t0").cancelled());
        has("Вернуть в список");
        app.onBackPressed();
        settle();
        has("Отменённые");
        tap("Netflix");
        tap("Вернуть в список");
        assertFalse(data().byId("t0").cancelled());
        // правка не сдвигает день списания
        Sub s = data().byId("t1");
        s.set("anchor", "2026-01-31");
        tap("Изменить");
        app.onBackPressed();
        app.onBackPressed();
        settle();
        app.push(new DetailScreen(app, "t1"));
        settle();
        tap("Изменить");
        fields().get(1).setText("2500");
        shot("08-edit");
        tap("Сохранить подписку");
        assertEquals("2026-01-31", data().byId("t1").text("anchor"));
        assertEquals(2500, data().byId("t1").price(), 0);
        tap("Удалить из приложения");
        ((AlertDialog) ShadowAlertDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        settle();
        assertNull(data().byId("t1"));
        assertTrue(data().deleted.containsKey("t1"));
        assertTrue(app.current() instanceof HomeScreen);
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h640dp-port-xhdpi")
    public void smallPhone() throws Exception {
        start();
        demo();
        add("Очень дорогая годовая подписка", 12345678, "KZT", "year", LocalDate.now().plusDays(2));
        app.refresh();
        shot("20-small-home");
        click("Календарь");
        shot("21-small-cal");
        click("Добавить");
        shot("22-small-add");
        click("Подписки");
        tap("Очень дорогая");
        shot("23-small-detail");
    }

    @Test
    public void settingsAndRates() throws Exception {
        start();
        demo();
        tap("Настройки");
        has("Курсы для итога");
        shot("09-settings");
        fields().get(0).setText("0");
        tap("Сохранить курсы");
        assertEquals(500, data().rates.get("USD"), 0);
        fields().get(0).setText("480,5");
        tap("Сохранить курсы");
        assertEquals(480.5, data().rates.get("USD"), 0);
    }

    @Test
    public void accountAndSync() throws Exception {
        start();
        add("Netflix", 4490, "KZT", "month", LocalDate.now());
        net.cloud = "{\"subs\":[{\"id\":\"web1\",\"name\":\"С сайта\",\"price\":100,\"anchor\":\"2026-01-05\",\"u\":5,\"custom\":1}],\"del\":{},\"rates\":{},\"ru\":0}";
        app.refresh();
        tap("Аккаунт");
        shot("10-login");
        fields().get(0).setText("a@b.kz");
        fields().get(1).setText("wrong");
        tap("Войти");
        assertFalse(app.cloud.signedIn());
        assertEquals("пароль не стёрт", "wrong", fields().get(1).getText().toString());
        fields().get(1).setText("secret1");
        net.conflicts = 1;
        tap("Войти");
        settle();
        assertTrue(app.cloud.signedIn());
        assertNotNull(data().byId("web1"));
        assertTrue(net.cloud.contains("Netflix"));
        assertTrue(net.cloud.contains("custom"));
        has("Синхронизировано");
        shot("11-account");
        // правка уходит в облако сама
        data().put(data().byId("t0").copy().set("price", 5000).set("u", System.currentTimeMillis()));
        app.store.save();
        for (int i = 0; i < 3; i++) settle();
        assertTrue(net.cloud.contains("5000"));
        // нет сети
        net.offline = true;
        tap("Синхронизировать");
        has("Нет связи");
        net.offline = false;
        // удалённое на другом устройстве пропадает и открытый экран это переживает
        net.cloud = "{\"subs\":[],\"del\":{\"t0\":" + (System.currentTimeMillis() + 1000) + "},\"rates\":{},\"ru\":0}";
        app.push(new DetailScreen(app, "t0"));
        settle();
        app.cloud.sync(null);
        settle();
        has("уже удалена");
        // вход переживает перезапуск, пароль нигде не лежит
        String saved = new String(java.nio.file.Files.readAllBytes(new File(app.getNoBackupFilesDir(), "account.json").toPath()), "UTF-8");
        assertFalse(saved.contains("secret1"));
        app.cloud.signOut();
        settle();
        assertFalse(app.cloud.signedIn());
        assertNotNull(data().byId("web1"));
    }

    public static class Sms extends ContentProvider {
        static List<Object[]> rows = new ArrayList<>();
        @Override public boolean onCreate() { return true; }
        @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
            MatrixCursor c = new MatrixCursor(new String[]{"body", "date"});
            for (Object[] r : rows) c.addRow(r);
            return c;
        }
        @Override public String getType(Uri u) { return null; }
        @Override public Uri insert(Uri u, ContentValues v) { return null; }
        @Override public int delete(Uri u, String s, String[] a) { return 0; }
        @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    }

    @Test
    public void autoSearch() throws Exception {
        Robolectric.buildContentProvider(Sms.class).create("sms");
        long day = 86400000L, now = System.currentTimeMillis();
        Sms.rows.clear();
        for (int i = 3; i >= 1; i--) {
            Sms.rows.add(new Object[]{"Покупка: 4 490,00 ₸. NETFLIX.COM. Доступно: 150 000 ₸", now - i * 30 * day});
            Sms.rows.add(new Object[]{"Oplata 2290.00 KZT SPOTIFY. Dostupno: 98 000 KZT", now - i * 30 * day + 3000});
            Sms.rows.add(new Object[]{"Оплата 12000 ₸ FITNESS PLANET. Остаток 5 000 ₸", now - i * 30 * day + 6000});
        }
        Sms.rows.add(new Object[]{"Ваш код 1234", now});
        start();
        add("Spotify", 2290, "KZT", "month", LocalDate.now()).set("cancelled", LocalDate.now().minusDays(100).toString());
        app.store.save();
        app.refresh();
        tap("Найти подписки автоматически");
        shot("12-scan");
        tap("Прочитать SMS");
        // разрешение ещё не дано
        app.onRequestPermissionsResult(11, new String[]{Manifest.permission.READ_SMS}, new int[]{-1});
        settle();
        has("Без доступа к SMS");
        has("Открыть настройки приложения");
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_SMS);
        tap("Прочитать SMS");
        for (int i = 0; i < 3; i++) settle();
        has("Найдено: 3");
        has("списали после отмены!");
        has("Добавить выбранные (1)");     // отменённое и сомнительное само не отмечается
        tap("FITNESS PLANET");
        has("Добавить выбранные (2)");
        shot("13-found");
        tap("Добавить выбранные");
        assertTrue(app.current() instanceof HomeScreen);
        assertEquals(3, data().subs.size());
        // повторный поиск не добавляет то, что уже есть
        tap("Найти подписки автоматически");
        tap("Прочитать SMS");
        for (int i = 0; i < 3; i++) settle();
        has("уже в списке");
        has("Добавить выбранные (0)");
        tap("Искать заново");
        fields().get(0).setText("Покупка 1 990 ₸ APPLE.COM/BILL 01.11.2026");
        tap("Найти в этом тексте");
        for (int i = 0; i < 3; i++) settle();
        has("Apple (App Store)");
    }

    @Test
    public void notificationsAreStoredOnlyWithMoney() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        NotifService.save(c, "Привет, как дела сегодня?", 1000);
        NotifService.save(c, "Покупка 4 490 ₸ NETFLIX", 1000);
        NotifService.save(c, "Покупка 4 490 ₸ NETFLIX", 2000);
        assertEquals(1, new org.json.JSONArray(NotifService.read(c)).length());
        for (int i = 0; i < 400; i++) NotifService.save(c, "Покупка " + i + " ₸ X", 100000 + i);
        assertEquals(NotifService.KEEP, new org.json.JSONArray(NotifService.read(c)).length());
    }

    @Test
    public void brokenFileAndBadDataDoNotCrash() throws Exception {
        File f = new File(RuntimeEnvironment.getApplication().getFilesDir(), "subs.json");
        try (FileOutputStream o = new FileOutputStream(f)) { o.write("{сломано".getBytes("UTF-8")); }
        start();
        has("Пока пусто");
        String[] kept = f.getParentFile().list((d, n) -> n.startsWith("subs.broken"));
        assertEquals(1, kept.length);
        Sub s = new Sub(new JSONObject("{\"id\":\"b\",\"name\":\"😀 клуб\",\"price\":\"x\",\"anchor\":\"?\",\"color\":\"красный\",\"currency\":\"XXX\",\"catalogId\":\"нет\"}"));
        data().put(s);
        app.refresh();
        tap("😀 клуб");
        tap("Изменить");
        app.onBackPressed();
        app.onBackPressed();
        click("Календарь");
        click("Добавить");
        click("Подписки");
    }

    @Test
    public void quickTapsKeepOneScreen() throws Exception {
        start();
        demo();
        for (int i = 0; i < 20; i++) {
            View v = find(root(), i % 3 == 0 ? "Календарь" : i % 3 == 1 ? "Добавить" : "Подписки");
            ((View) v.getParent()).performClick();
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40));
        }
        settle();
        ViewGroup stage = (ViewGroup) app.current().view.getParent();
        assertEquals(1, stage.getChildCount());
        assertEquals(1f, app.current().view.getAlpha(), 0.01f);
        // пауза и возврат
        controller.pause().resume();
        settle();
    }
}
