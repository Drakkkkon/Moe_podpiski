package kz.drakkkkon.podpiski.ui;

import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import kz.drakkkkon.podpiski.MainActivity;

/** Вход в общий аккаунт. */
public final class AccountScreen extends Screen {
    private static final int LOGIN = 0, REGISTER = 1, RESET = 2;
    private int mode = LOGIN;
    private boolean busy;
    private String mail = "", error, ok;
    private EditText mailField, pass, pass2;
    private TextView status, go;

    public AccountScreen(MainActivity app) { super(app); }

    @Override
    public void dataChanged() { statusChanged(); }

    public void statusChanged() {
        if (status != null) status.setText(app.cloud.status());
        // вход мог закончиться сам (устаревший ключ) — перерисовать форму
        if (app.cloud.signedIn() == (mailField != null) && !busy) refresh();
    }

    @Override
    protected void fill() {
        mailField = pass = pass2 = null;
        status = null;
        backBar("Аккаунт");
        if (app.cloud.signedIn()) {
            LinearLayout p = ui.panel(Ui.CARD, 22, 16);
            p.addView(ui.bold("Вы вошли как", 13, Ui.MUTE));
            ui.add(p, ui.heavy(app.cloud.email(), 16, Ui.INK), 6);
            status = ui.hint(app.cloud.status());
            ui.add(p, status, 10);
            ui.add(body, p, 14);
            ui.add(body, ui.button("Синхронизировать сейчас", Ui.PRIMARY, () -> app.cloud.sync(e -> app.toast(e == null ? "Синхронизировано" : e))), 14);
            ui.add(body, ui.button("Выйти", Ui.OUTLINE, () -> {
                app.cloud.signOut();
                app.toast("Вы вышли. Подписки остались на телефоне.");
                refresh();
            }), 8);
            return;
        }
        ui.add(body, ui.head(mode == REGISTER ? "Регистрация" : mode == RESET ? "Смена пароля" : "Вход", 22, Ui.INK), 18);
        ui.add(body, ui.hint("Один аккаунт для всех сайтов Drakkkkon. Подписки сами переходят между телефоном и компьютером."), 10);
        mailField = ui.input(mail, "Почта", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        ui.add(body, mailField, 16);
        if (mode != RESET) {
            pass = ui.input("", "Пароль", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            ui.add(body, pass, 8);
        }
        if (mode == REGISTER) {
            pass2 = ui.input("", "Пароль ещё раз", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            ui.add(body, pass2, 8);
        }
        if (error != null) ui.add(body, ui.note(error), 10);
        if (ok != null) ui.add(body, ui.hint(ok), 10);
        go = ui.button(busy ? "Подождите…" : mode == REGISTER ? "Создать аккаунт" : mode == RESET ? "Прислать письмо" : "Войти", Ui.PRIMARY, this::submit);
        go.setEnabled(!busy);
        ui.add(body, go, 14);
        ui.add(body, ui.button(mode == LOGIN ? "Регистрация" : "Вход", Ui.OUTLINE, () -> mode(mode == LOGIN ? REGISTER : LOGIN)), 8);
        if (mode == LOGIN) ui.add(body, ui.button("Забыли пароль?", Ui.OUTLINE, () -> mode(RESET)), 8);
    }

    private void mode(int m) {
        if (busy) return;
        mail = mailField.getText().toString();
        mode = m;
        error = ok = null;
        refresh();
    }

    private void fail(String text) {
        error = text;
        app.toast(text);
    }

    private void submit() {
        if (busy) return;
        mail = mailField.getText().toString().trim();
        String password = pass == null ? "" : pass.getText().toString();
        error = ok = null;
        if (mail.isEmpty()) { fail("Введите почту."); return; }
        if (mode != RESET && password.isEmpty()) { fail("Введите пароль."); return; }
        if (mode == REGISTER && password.length() < 6) { fail("Пароль — не меньше 6 символов."); return; }
        if (mode == REGISTER && !password.equals(pass2.getText().toString())) { fail("Пароли не совпадают."); return; }
        app.hideKeyboard();
        busy = true;
        go.setText("Подождите…");
        go.setEnabled(false);
        // поля не перерисовываем при ошибке, чтобы не стирать пароль
        if (mode == RESET) app.cloud.resetPassword(mail, e -> {
            busy = false;
            go.setText("Прислать письмо");
            go.setEnabled(true);
            if (e != null) fail(e);
            else {
                mode = LOGIN;
                ok = "Письмо для смены пароля отправлено на " + mail + ". Если его нет — проверьте «Спам».";
            }
            if (e == null) refresh();
        });
        else app.cloud.signIn(mail, password, mode == REGISTER, e -> {
            busy = false;
            if (e != null) {
                go.setText(mode == REGISTER ? "Создать аккаунт" : "Войти");
                go.setEnabled(true);
                fail(e);
                return;
            }
            app.celebrate(mode == REGISTER ? "Аккаунт создан" : "Вы вошли");
            refresh();
        });
    }
}
