package kz.drakkkkon.podpiski.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import android.util.Log;

import kz.drakkkkon.podpiski.core.Data;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Данные на телефоне. Все обращения — из главного потока. */
public final class Store {
    public interface Listener { void changed(boolean fromCloud); }

    private final AtomicFile file;
    private final SharedPreferences prefs;
    private Data data = new Data();
    private Listener listener;

    public Store(Context context) {
        file = new AtomicFile(new File(context.getFilesDir(), "subs.json"));
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        if (!file.getBaseFile().exists()) return;
        try {
            data = Data.parse(new String(file.readFully(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            Log.e("Store", "файл данных не читается", e);
            // испорченный файл не затираем молча: оставляем копию
            file.getBaseFile().renameTo(new File(context.getFilesDir(), "subs.broken." + System.currentTimeMillis() + ".json"));
        }
    }

    public Data data() { return data; }

    public void listen(Listener l) { listener = l; }

    /** сохранить после правки пользователя */
    public void save() {
        write();
        if (listener != null) listener.changed(false);
    }

    /** принять объединённые данные из аккаунта */
    public void replace(Data merged) {
        data = merged;
        write();
        if (listener != null) listener.changed(true);
    }

    private void write() {
        FileOutputStream out = null;
        try {
            out = file.startWrite();
            out.write(data.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch (IOException e) {
            Log.e("Store", "не удалось сохранить", e);
            if (out != null) file.failWrite(out);
        }
    }

    public boolean netImages() { return prefs.getBoolean("netImages", true); }

    public void netImages(boolean on) { prefs.edit().putBoolean("netImages", on).apply(); }
}
