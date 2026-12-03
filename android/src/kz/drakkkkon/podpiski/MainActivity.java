package kz.drakkkkon.podpiski;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import kz.drakkkkon.podpiski.core.Catalog;
import kz.drakkkkon.podpiski.data.Cloud;
import kz.drakkkkon.podpiski.data.Icons;
import kz.drakkkkon.podpiski.data.Net;
import kz.drakkkkon.podpiski.data.Store;
import kz.drakkkkon.podpiski.ui.AccountScreen;
import kz.drakkkkon.podpiski.ui.CalendarScreen;
import kz.drakkkkon.podpiski.ui.EditScreen;
import kz.drakkkkon.podpiski.ui.HomeScreen;
import kz.drakkkkon.podpiski.ui.ScanScreen;
import kz.drakkkkon.podpiski.ui.Screen;
import kz.drakkkkon.podpiski.ui.DetailScreen;
import kz.drakkkkon.podpiski.ui.Ui;
import kz.drakkkkon.podpiski.ui.Views;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Мое_подписки. Всё работает на телефоне без интернета; сеть нужна для аккаунта, картинок и проверки обновлений.
 * SMS и уведомления читаются на телефоне и никуда не отправляются.
 */
public class MainActivity extends Activity {
    private static final String UPDATE_URL = "https://drakkkkon.github.io/maymani/updates/podpiski.json";
    private static final int REQ_SMS = 11, REQ_PICTURE = 12;
    private static final int[] PALETTE = {0xff2b7fbf, 0xffc0283a, 0xff1da45a, 0xff5a7bb0, 0xffe0452b, 0xff7a4fd0, 0xff6b756f, 0xffe0a02b, 0xff10a37f, 0xffd6405a};

    public Ui ui;
    public Catalog catalog;
    public Store store;
    public Icons icons;
    public Cloud cloud;
    /** описание новой версии, если она есть */
    public JSONObject update;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private final List<Screen> stack = new ArrayList<>();
    private FrameLayout root, stage;
    private LinearLayout bar;
    private View pill, fade;
    private final List<LinearLayout> tabs = new ArrayList<>();
    private ScanScreen waitingSms;
    private String pictureFor;
    private Runnable pictureDone;
    private LocalDate shownDay;
    private boolean keyboard, wasPaused;
    private final Runnable periodic = new Runnable() {
        @Override
        public void run() {
            if (cloud.signedIn()) cloud.sync(null);
            main.postDelayed(this, 60000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        catalog = new Catalog(asset("catalog.json"));
        store = new Store(this);
        icons = new Icons(this, store, catalog);
        cloud = new Cloud(this, store);
        if (state != null) pictureFor = state.getString("pictureFor");
        build();
        store.listen(fromCloud -> {
            if (!fromCloud) cloud.schedule();
            else if (current() != null) current().dataChanged();
        });
        cloud.onStatus(() -> {
            if (current() instanceof AccountScreen) ((AccountScreen) current()).statusChanged();
        });
        tab("home");
        checkUpdate();
    }

    private String asset(String name) {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(name, e);
        }
    }

    @SuppressWarnings("deprecation")
    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        stage = new FrameLayout(this);
        root.addView(stage, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        fade = new View(this);
        fade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Ui.BG, Ui.BG, 0x000e1014}));
        root.addView(fade, new FrameLayout.LayoutParams(Ui.MATCH, ui.dp(96), Gravity.BOTTOM));

        FrameLayout holder = new FrameLayout(this);
        holder.setBackground(ui.shape(Ui.CARD2, 26, Ui.LINE));
        holder.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        pill = new View(this);
        pill.setBackground(ui.shape(Ui.ACC, 20, 0));
        holder.addView(pill, new FrameLayout.LayoutParams(0, ui.dp(48)));
        bar = ui.row();
        String[][] items = {{"home", "Подписки"}, {"cal", "Календарь"}, {"add", "Добавить"}};
        int[] res = {R.drawable.ic_home, R.drawable.ic_cal, R.drawable.ic_add};
        for (int i = 0; i < items.length; i++) {
            String id = items[i][0];
            LinearLayout b = ui.row();
            b.setGravity(Gravity.CENTER);
            b.setTag(id);
            b.setContentDescription(items[i][1]);
            b.addView(ui.icon(res[i], Ui.MUTE, 19));
            // на узком телефоне подписи мельче, чтобы «Календарь» помещался целиком
            boolean narrow = getResources().getConfiguration().screenWidthDp < 360;
            TextView t = Ui.oneLine(ui.bold(items[i][1], narrow ? 11 : 12.5f, Ui.MUTE));
            LinearLayout.LayoutParams p = ui.lp(Ui.WRAP, Ui.WRAP);
            p.leftMargin = ui.dp(5);
            b.addView(t, p);
            ui.pressable(b, 20, () -> tab(id));
            bar.addView(b, ui.lp(0, ui.dp(48), 1));
            tabs.add(b);
        }
        holder.addView(bar, new FrameLayout.LayoutParams(Ui.MATCH, ui.dp(48)));
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM);
        int side = getResources().getConfiguration().screenWidthDp < 360 ? 8 : 18;
        hp.setMargins(ui.dp(side), 0, ui.dp(side), ui.dp(14));
        root.addView(holder, hp);
        // ширина «таблетки» зависит от ширины панели
        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) main.post(() -> movePill(false));
        });

        // отступы под системные панели и клавиатуру
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int left, top, right, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                left = i.left;
                top = i.top;
                right = i.right;
                bottom = i.bottom;
                keyboard = in.isVisible(WindowInsets.Type.ime());
            } else {
                left = in.getSystemWindowInsetLeft();
                top = in.getSystemWindowInsetTop();
                right = in.getSystemWindowInsetRight();
                bottom = in.getSystemWindowInsetBottom();
                keyboard = bottom > ui.dp(120);
            }
            v.setPadding(left, top, right, bottom);
            showBar();
            return in.consumeSystemWindowInsets();
        });
        setContentView(root);
        // одинаково на всех версиях: приложение само учитывает системные панели и клавиатуру
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
    }

    private void showBar() {
        boolean on = current() != null && current().tab() != null && !keyboard;
        View holder = (View) bar.getParent();
        holder.setVisibility(on ? View.VISIBLE : View.GONE);
        fade.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private void movePill(boolean animate) {
        Screen s = current();
        if (s == null || s.tab() == null || bar.getWidth() == 0) return;
        int w = bar.getWidth() / tabs.size(), index = 0;
        for (int i = 0; i < tabs.size(); i++) {
            LinearLayout t = tabs.get(i);
            boolean on = s.tab().equals(t.getTag());
            if (on) index = i;
            ((ImageView) t.getChildAt(0)).setImageTintList(android.content.res.ColorStateList.valueOf(on ? Ui.AINK : Ui.MUTE));
            ((TextView) t.getChildAt(1)).setTextColor(on ? Ui.AINK : Ui.MUTE);
        }
        ViewGroup.LayoutParams p = pill.getLayoutParams();
        if (p.width != w) {
            p.width = w;
            pill.setLayoutParams(p);
        }
        if (animate) pill.animate().translationX(index * w).setDuration(280).setInterpolator(new OvershootInterpolator(.9f)).start();
        else pill.setTranslationX(index * w);
    }

    // ---------- переходы между экранами ----------
    public Screen current() { return stack.isEmpty() ? null : stack.get(stack.size() - 1); }

    /** from: 1 — новый экран справа, -1 — слева, 0 — снизу */
    private void show(View old, int from) {
        Screen s = current();
        View v = s.view;
        // прерванные переходы доводим до конца
        for (int i = stage.getChildCount() - 1; i >= 0; i--) {
            View child = stage.getChildAt(i);
            child.animate().cancel();
            if (child != old || child == v) stage.removeViewAt(i);
        }
        v.animate().cancel();
        stage.addView(v);
        s.enter();
        v.setAlpha(0);
        v.setTranslationX(from * ui.dp(60));
        v.setTranslationY(from == 0 ? ui.dp(16) : 0);
        v.animate().alpha(1).translationX(0).translationY(0).setDuration(240).setInterpolator(new DecelerateInterpolator()).start();
        if (old != null && old != v) {
            old.setAlpha(1);
            old.setTranslationX(0);
            old.setTranslationY(0);
            old.animate().alpha(0).translationX(-from * ui.dp(40)).setDuration(160).withEndAction(() -> stage.removeView(old)).start();
        }
        shownDay = LocalDate.now();
        showBar();
        movePill(old != null);
        root.requestApplyInsets();
    }

    private View currentView() { return current() == null ? null : current().view; }

    public void push(Screen s) {
        if (current() != null && current().getClass() == s.getClass() && !(s instanceof DetailScreen)) return;
        hideKeyboard();
        View old = currentView();
        stack.add(s);
        show(old, 1);
    }

    public void back() {
        if (stack.size() < 2) return;
        hideKeyboard();
        View old = currentView();
        stack.remove(stack.size() - 1);
        show(old, -1);
    }

    public void tab(String id) {
        if (stack.size() == 1 && id.equals(current().tab())) return;
        hideKeyboard();
        View old = currentView();
        String was = current() == null ? null : current().tab();
        stack.clear();
        stack.add(id.equals("cal") ? new CalendarScreen(this) : id.equals("add") ? new EditScreen(this, null) : new HomeScreen(this));
        show(old, was == null ? 0 : order(id) > order(was) ? 1 : -1);
    }

    private static int order(String tab) { return tab.equals("home") ? 0 : tab.equals("cal") ? 1 : 2; }

    public void openAdd(Catalog.Service service) {
        View old = currentView();
        stack.clear();
        stack.add(new EditScreen(this, null).preset(service));
        show(old, 1);
    }

    /** после добавления: на главную и открыть новую подписку */
    public void saved(String id) {
        View old = currentView();
        stack.clear();
        stack.add(new HomeScreen(this));
        stack.add(new DetailScreen(this, id));
        show(old, 1);
    }

    public void refresh() {
        if (current() != null) current().refresh();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (stack.size() > 1) back();
        else if (current() != null && !"home".equals(current().tab())) tab("home");
        else super.onBackPressed();
    }

    // ---------- сообщения ----------
    public void toast(String text) {
        View old = root.findViewWithTag("toast");
        if (old != null) root.removeView(old);
        TextView t = ui.heavy(text, 14, Ui.AINK);
        t.setTag("toast");
        t.setGravity(Gravity.CENTER);
        t.setBackground(ui.shape(Ui.INK, 14, 0));
        t.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.setMargins(ui.dp(24), 0, ui.dp(24), ui.dp(92));
        root.addView(t, p);
        t.setAlpha(0);
        t.setTranslationY(ui.dp(16));
        t.animate().alpha(1).translationY(0).setDuration(200).start();
        main.postDelayed(() -> root.removeView(t), 2800);
    }

    /** галочка во весь экран и подпись */
    public void celebrate(String text) {
        Views.Check check = new Views.Check(this);
        FrameLayout veil = new FrameLayout(this);
        veil.setBackgroundColor(0x99000000);
        veil.addView(check, new FrameLayout.LayoutParams(ui.dp(110), ui.dp(110), Gravity.CENTER));
        root.addView(veil);
        veil.setAlpha(0);
        veil.animate().alpha(1).setDuration(150).start();
        main.postDelayed(() -> veil.animate().alpha(0).setDuration(250).withEndAction(() -> root.removeView(veil)).start(), 900);
        main.postDelayed(() -> root.removeView(veil), 1500);
        toast(text);
    }

    // ---------- система ----------
    public int colorForInt(String name) {
        return PALETTE[Integer.remainderUnsigned(name.hashCode(), PALETTE.length)];   // тот же цвет, что на сайте
    }

    public String colorFor(String name) { return String.format("#%06X", colorForInt(name) & 0xffffff); }

    public void background(Runnable r) { work.execute(r); }

    public void browse(String url) {
        if (url == null || !url.matches("(?i)^https?://.*")) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            toast("На телефоне нет браузера для этой ссылки");
        }
    }

    public void hideKeyboard() {
        View f = getCurrentFocus();
        if (f == null) return;
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
        f.clearFocus();
    }

    public boolean hasNotifAccess() {
        String s = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(getPackageName() + "/");
    }

    public void openNotifSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Exception e) {
            toast("Откройте: Настройки → Уведомления → Доступ к уведомлениям");
        }
    }

    public void openAppSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            toast("Откройте настройки телефона → Приложения");
        }
    }

    public void requestSms(ScanScreen screen) {
        waitingSms = screen;
        requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_SMS);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code != REQ_SMS || waitingSms == null || res.length == 0) return;
        if (current() == waitingSms) waitingSms.smsAnswer(res[0] == PackageManager.PERMISSION_GRANTED);
        waitingSms = null;
    }

    public void pickPicture(String id, Runnable done) {
        pictureFor = id;
        pictureDone = done;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try {
            startActivityForResult(i, REQ_PICTURE);
        } catch (Exception e) {
            toast("На телефоне нет приложения для выбора картинок");
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        if (code != REQ_PICTURE || result != RESULT_OK || data == null || data.getData() == null || pictureFor == null) return;
        Runnable done = pictureDone;
        icons.saveOwn(pictureFor, data.getData(), ok -> {
            if (!ok) toast("Не получилось открыть картинку");
            else if (done != null) done.run();
            else refresh();
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("pictureFor", pictureFor);
    }

    public String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    @SuppressWarnings("deprecation")
    private int versionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    private void checkUpdate() {
        int mine = versionCode();
        background(() -> {
            try {
                Net.Reply r = Net.get(UPDATE_URL + "?t=" + System.currentTimeMillis());
                if (r.code != 200) return;
                JSONObject o = new JSONObject(r.text());
                if (o.optInt("versionCode") <= mine) return;
                main.post(() -> {
                    update = o;
                    if (current() instanceof HomeScreen) refresh();
                });
            } catch (IOException | JSONException ignored) {
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // вернулись из настроек доступа или наступил новый день (при первом запуске не перерисовываем: идёт анимация)
        Screen s = current();
        if (wasPaused && s != null && (!LocalDate.now().equals(shownDay) || !(s instanceof EditScreen || s instanceof AccountScreen))) {
            s.dataChanged();
            if (s instanceof ScanScreen) s.refresh();
            shownDay = LocalDate.now();
        }
        main.removeCallbacks(periodic);
        main.post(periodic);
    }

    @Override
    protected void onPause() {
        wasPaused = true;
        main.removeCallbacks(periodic);
        super.onPause();
    }
}
