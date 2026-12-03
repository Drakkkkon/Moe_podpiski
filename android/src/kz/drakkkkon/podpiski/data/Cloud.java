package kz.drakkkkon.podpiski.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;

import kz.drakkkkon.podpiski.core.Data;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Общий аккаунт Firebase (тот же, что на сайтах Drakkkkon) через обычные веб-запросы.
 * Данные лежат в users/&lt;uid&gt;/apps/podpiski = { json, updatedAt, v } — формат сайта.
 * Пароль не сохраняется: на телефоне остаётся только ключ продления входа (вне резервных копий).
 */
public final class Cloud {
    public interface Done { void done(String error); }

    static final String KEY = "AIzaSyB27Rqisiz2OyavjImphW-M0PBg5hbIdiE";
    static final String DB = "https://money99774-default-rtdb.firebaseio.com";
    private static final String AUTH = "https://identitytoolkit.googleapis.com/v1/accounts:";
    private static final String REFRESH = "https://securetoken.googleapis.com/v1/token?key=" + KEY;

    private final Store store;
    private final AtomicFile file;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ExecutorService io = Executors.newSingleThreadExecutor();
    private final Runnable later = () -> sync(null);

    // читаются и пишутся только из главного потока
    private String email, uid, refresh;
    private String status = "";
    private boolean running, again;
    private int session;
    private Runnable onStatus;
    // только фоновый поток
    private String idToken;
    private long idUntil;
    private int idSession = -1;

    public Cloud(Context context, Store store) {
        this.store = store;
        file = new AtomicFile(new File(context.getNoBackupFilesDir(), "account.json"));
        try {
            if (file.getBaseFile().exists()) {
                JSONObject o = new JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
                email = o.getString("email");
                uid = o.getString("uid");
                refresh = o.getString("refresh");
            }
        } catch (IOException | JSONException e) {
            email = uid = refresh = null;
        }
    }

    /** для тестов: выполнять всё на своём исполнителе */
    public void executor(ExecutorService e) { io = e; }

    public boolean signedIn() { return refresh != null; }
    public String email() { return email == null ? "" : email; }
    public String status() { return status; }
    public void onStatus(Runnable r) { onStatus = r; }

    private void say(String text) {
        status = text;
        if (onStatus != null) onStatus.run();
    }

    // ---------- вход ----------
    public void signIn(String mail, String password, boolean register, Done done) {
        int s = ++session;
        io.execute(() -> {
            try {
                JSONObject o = post(AUTH + (register ? "signUp" : "signInWithPassword") + "?key=" + KEY,
                        new JSONObject().put("email", mail).put("password", password).put("returnSecureToken", true));
                String id = o.getString("idToken"), rt = o.getString("refreshToken"), u = o.getString("localId");
                long until = System.currentTimeMillis() + (o.optLong("expiresIn", 3600) - 60) * 1000;
                main.post(() -> {
                    if (s != session) return;
                    email = o.optString("email", mail);
                    uid = u;
                    refresh = rt;
                    io.execute(() -> { idToken = id; idUntil = until; idSession = s; });
                    persist();
                    done.done(null);
                    sync(null);
                });
            } catch (Exception e) {
                main.post(() -> done.done(explain(e)));
            }
        });
    }

    public void resetPassword(String mail, Done done) {
        io.execute(() -> {
            String error = null;
            try {
                post(AUTH + "sendOobCode?key=" + KEY, new JSONObject().put("requestType", "PASSWORD_RESET").put("email", mail));
            } catch (Exception e) {
                error = explain(e);
            }
            String res = error;
            main.post(() -> done.done(res));
        });
    }

    public void signOut() {
        session++;
        email = uid = refresh = null;
        main.removeCallbacks(later);
        file.delete();
        say("");
    }

    private void persist() {
        FileOutputStream out = null;
        try {
            out = file.startWrite();
            out.write(new JSONObject().put("email", email).put("uid", uid).put("refresh", refresh).toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch (IOException | JSONException e) {
            if (out != null) file.failWrite(out);
        }
    }

    // ---------- синхронизация ----------
    public void schedule() {
        if (!signedIn()) return;
        main.removeCallbacks(later);
        main.postDelayed(later, 2500);
    }

    private static final class Remote {
        Data data;      // null — в облаке пусто
        String etag;
    }

    public void sync(Done done) {
        main.removeCallbacks(later);
        if (!signedIn()) {
            if (done != null) done.done("Вы не вошли в аккаунт");
            return;
        }
        if (running) {
            again = true;
            if (done != null) done.done(null);
            return;
        }
        running = true;
        say("Синхронизация…");
        step(session, uid, refresh, 0, done);
    }

    private void finish(int s, String error, Done done) {
        running = false;
        if (s == session) say(error == null ? "Синхронизировано " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date()) : error);
        if (done != null) done.done(error);
        if (again) {
            again = false;
            schedule();
        }
    }

    private void step(int s, String user, String rt, int attempt, Done done) {
        io.execute(() -> {
            try {
                String url = DB + "/users/" + URLEncoder.encode(user, "UTF-8") + "/apps/podpiski.json?auth=" + token(s, rt);
                Net.Reply r = Net.send("GET", url, header("X-Firebase-ETag", "true"), null);
                check(r);
                Remote remote = new Remote();
                remote.etag = r.etag;
                String body = r.text().trim();
                if (!body.equals("null")) remote.data = Data.parse(new JSONObject(body).getString("json"));
                main.post(() -> {
                    if (s != session) {
                        finish(s, null, done);
                        return;
                    }
                    Data merged = remote.data == null ? store.data().copy() : Data.merge(store.data(), remote.data);
                    if (!merged.canonical().equals(store.data().canonical())) store.replace(merged);
                    if (remote.data != null && merged.canonical().equals(remote.data.canonical())) finish(s, null, done);
                    else upload(s, user, rt, merged.toString(), remote.etag, attempt, done);
                });
            } catch (Exception e) {
                main.post(() -> fail(s, e, done));
            }
        });
    }

    private void upload(int s, String user, String rt, String json, String etag, int attempt, Done done) {
        io.execute(() -> {
            try {
                String url = DB + "/users/" + URLEncoder.encode(user, "UTF-8") + "/apps/podpiski.json?auth=" + token(s, rt);
                JSONObject body = new JSONObject().put("json", json).put("updatedAt", new JSONObject().put(".sv", "timestamp")).put("v", 1);
                // if-match: если пока мы думали, другое устройство записало своё — читаем и объединяем заново
                Net.Reply r = Net.send("PUT", url, etag == null ? null : header("if-match", etag), body.toString());
                if (r.code == 412 && attempt < 3) {
                    main.post(() -> step(s, user, rt, attempt + 1, done));
                    return;
                }
                check(r);
                main.post(() -> finish(s, null, done));
            } catch (Exception e) {
                main.post(() -> fail(s, e, done));
            }
        });
    }

    private void fail(int s, Exception e, Done done) {
        String code = e.getMessage() == null ? "" : e.getMessage();
        if (s == session && code.matches("(?s).*(TOKEN_EXPIRED|USER_DISABLED|USER_NOT_FOUND|INVALID_REFRESH_TOKEN).*")) {
            running = false;
            again = false;
            signOut();
            say("Вход устарел — войдите в аккаунт снова");
            if (done != null) done.done(status);
            return;
        }
        finish(s, explain(e), done);
    }

    /** фоновый поток */
    private String token(int s, String rt) throws IOException, JSONException {
        if (idSession == s && idToken != null && System.currentTimeMillis() < idUntil) return idToken;
        Net.Reply r = Net.send("POST", REFRESH, header("Content-Type", "application/x-www-form-urlencoded"),
                "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(rt, "UTF-8"));
        check(r);
        JSONObject o = new JSONObject(r.text());
        idToken = o.getString("id_token");
        idUntil = System.currentTimeMillis() + (o.optLong("expires_in", 3600) - 60) * 1000;
        idSession = s;
        return idToken;
    }

    private static Map<String, String> header(String k, String v) {
        Map<String, String> m = new HashMap<>();
        m.put(k, v);
        return m;
    }

    private static JSONObject post(String url, JSONObject body) throws IOException, JSONException {
        Net.Reply r = Net.send("POST", url, header("Content-Type", "application/json"), body.toString());
        check(r);
        return new JSONObject(r.text());
    }

    private static void check(Net.Reply r) throws IOException {
        if (r.code >= 200 && r.code < 300) return;
        String message = "HTTP " + r.code;
        try {
            JSONObject o = new JSONObject(r.text());
            Object err = o.opt("error");
            message = err instanceof JSONObject ? ((JSONObject) err).optString("message", message) : String.valueOf(err);
        } catch (JSONException ignored) {
        }
        throw new IOException(message);
    }

    static String explain(Exception e) {
        String m = String.valueOf(e.getMessage());
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketException || e instanceof java.net.SocketTimeoutException
                || e instanceof javax.net.ssl.SSLException) return "Нет связи с сервером. Проверьте интернет.";
        if (m.contains("EMAIL_EXISTS")) return "Аккаунт с этой почтой уже есть. Нажмите «Войти».";
        if (m.contains("INVALID_EMAIL")) return "Почта записана неправильно.";
        if (m.contains("WEAK_PASSWORD")) return "Слишком простой пароль: нужно не меньше 6 символов.";
        if (m.contains("INVALID_LOGIN_CREDENTIALS") || m.contains("INVALID_PASSWORD") || m.contains("EMAIL_NOT_FOUND")) return "Неверная почта или пароль.";
        if (m.contains("TOO_MANY_ATTEMPTS")) return "Слишком много попыток. Подождите несколько минут.";
        if (m.contains("USER_DISABLED")) return "Этот аккаунт отключён.";
        if (m.toLowerCase(java.util.Locale.ROOT).contains("permission")) return "Нет доступа к данным аккаунта. Выйдите и войдите снова.";
        if (e instanceof JSONException) return "Данные в облаке не читаются — на телефоне всё сохранено.";
        return "Ошибка: " + m;
    }
}
