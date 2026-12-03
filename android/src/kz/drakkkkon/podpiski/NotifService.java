package kz.drakkkkon.podpiski;

import android.app.Notification;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.regex.Pattern;

/**
 * Запоминает только уведомления с суммой денег (банки, магазины). Всё хранится на телефоне,
 * приложение читает эти записи, чтобы найти подписки. Уведомления самого приложения не сохраняются.
 */
public class NotifService extends NotificationListenerService {
    public static final Pattern MONEY = Pattern.compile("(\\d[ \\u00a0\\u202f]?(₸|тг|тенге|kzt|₽|руб|rub|\\$|usd|€|eur|£|gbp|₴|uah|грн|kgs|сом|₺|try|aed|byn))|((₸|kzt|rub|\\$|usd|€|eur|£|gbp)\\s?\\d)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    static final int KEEP = 300;

    public static String read(Context c) {
        synchronized (NotifService.class) {
            return c.getSharedPreferences("podpiski", MODE_PRIVATE).getString("notifs", "[]");
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;
            Notification n = sbn.getNotification();
            if (n == null || n.extras == null) return;
            Bundle e = n.extras;
            CharSequence title = e.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = e.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (text == null) text = e.getCharSequence(Notification.EXTRA_TEXT);
            save(this, ((title == null ? "" : title + ". ") + (text == null ? "" : text)).trim(), sbn.getPostTime());
        } catch (Exception ignored) {
        }
    }

    static void save(Context c, String all, long when) throws org.json.JSONException {
        if (all.length() < 8 || all.length() > 600 || !MONEY.matcher(all).find()) return;
        synchronized (NotifService.class) {
            SharedPreferences p = c.getSharedPreferences("podpiski", MODE_PRIVATE);
            JSONArray old = new JSONArray(p.getString("notifs", "[]"));
            for (int i = Math.max(0, old.length() - 20); i < old.length(); i++) {
                JSONObject o = old.getJSONObject(i);
                if (o.getString("t").equals(all) && Math.abs(o.getLong("d") - when) < 60000) return;   // тот же текст — повтор
            }
            old.put(new JSONObject().put("t", all).put("d", when));
            JSONArray cut = new JSONArray();
            for (int i = Math.max(0, old.length() - KEEP); i < old.length(); i++) cut.put(old.get(i));
            p.edit().putString("notifs", cut.toString()).apply();
        }
    }
}
