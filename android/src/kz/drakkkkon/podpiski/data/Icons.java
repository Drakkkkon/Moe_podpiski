package kz.drakkkkon.podpiski.data;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import kz.drakkkkon.podpiski.core.Catalog;
import kz.drakkkkon.podpiski.core.Links;
import kz.drakkkkon.podpiski.core.Sub;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Картинки подписок: своя из галереи → выбранная из интернета → из каталога → значок сайта →
 * поиск по названию в App Store. Скачанное лежит на телефоне и повторно не загружается.
 */
public final class Icons {
    public interface Got { void got(Bitmap picture); }
    public interface Results { void results(List<String[]> nameAndUrl, boolean failed); }

    private static final int SIZE = 256;

    private final Context context;
    private final Store store;
    private final Catalog catalog;
    private final File cache, own;
    private final SharedPreferences found;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ExecutorService io = Executors.newFixedThreadPool(3);
    private final LruCache<String, Bitmap> memory = new LruCache<String, Bitmap>(8 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap b) { return b.getByteCount() / 1024; }
    };
    private final Set<String> failed = java.util.Collections.synchronizedSet(new HashSet<>());

    public Icons(Context context, Store store, Catalog catalog) {
        this.context = context.getApplicationContext();
        this.store = store;
        this.catalog = catalog;
        cache = new File(context.getCacheDir(), "icons");
        own = new File(context.getFilesDir(), "icons");
        cache.mkdirs();
        own.mkdirs();
        found = context.getSharedPreferences("found-icons", Context.MODE_PRIVATE);
    }

    public void executor(ExecutorService e) { io = e; }

    private File ownFile(String id) { return new File(own, id.replaceAll("[^A-Za-z0-9_-]", "_") + ".png"); }

    public boolean hasOwn(String id) { return ownFile(id).exists(); }

    /** сразу из памяти, если уже загружали; иначе null */
    public Bitmap cached(Sub s) { return memory.get(key(s)); }

    private String key(Sub s) {
        File f = ownFile(s.id());
        Catalog.Service c = s.service(catalog);
        return f.exists() ? "own:" + s.id() + ":" + f.lastModified() : s.text("icon") + "|" + (c == null ? "n:" + norm(s.name()) : "c:" + c.id) + "|" + s.text("cancel");
    }

    public void load(Sub s, Got got) {
        String key = key(s);
        Bitmap b = memory.get(key);
        if (b != null) {
            got.got(b);
            return;
        }
        Sub copy = s.copy();
        boolean net = store.netImages();
        io.execute(() -> {
            Bitmap picture = resolve(copy, net);
            if (picture == null) return;
            memory.put(key, picture);
            main.post(() -> got.got(picture));
        });
    }

    public void load(String url, Got got) {
        Bitmap b = memory.get(url);
        if (b != null) {
            got.got(b);
            return;
        }
        boolean net = store.netImages();
        io.execute(() -> {
            Bitmap picture = fetch(url, net);
            if (picture == null) return;
            memory.put(url, picture);
            main.post(() -> got.got(picture));
        });
    }

    private Bitmap resolve(Sub s, boolean net) {
        File f = ownFile(s.id());
        if (f.exists()) return BitmapFactory.decodeFile(f.getPath());
        Catalog.Service c = s.service(catalog);
        List<String> urls = new ArrayList<>();
        String chosen = Links.safe(s.text("icon"));
        if (chosen.startsWith("https://")) urls.add(chosen);
        String domain = "";
        if (c != null) {
            if (!c.icon.isEmpty()) urls.add(c.icon);
            domain = c.domain;
        }
        for (String url : urls) {
            Bitmap b = fetch(url, net);
            if (b != null) return b;
        }
        // незнакомая подписка: ищем приложение с тем же названием
        if (c == null) {
            String url = byName(s.name(), net);
            Bitmap b = url.isEmpty() ? null : fetch(url, net);
            if (b != null) return b;
            String link = Links.safe(s.text("cancel"));
            if (!link.isEmpty()) domain = Links.host(link);
        }
        if (domain.isEmpty()) return null;
        Bitmap b = fetch("https://www.google.com/s2/favicons?domain=" + domain + "&sz=128", net);
        return b != null ? b : fetch("https://icons.duckduckgo.com/ip3/" + domain + ".ico", net);
    }

    static String norm(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", ""); }

    /** подходит ли найденное приложение: название начинается с названия подписки */
    static boolean sameName(String wanted, String app) {
        String w = norm(wanted), a = norm(app.split("[:\\-–—|]", 2)[0]);
        return w.length() >= 3 && (a.equals(w) || norm(app).equals(w) || a.length() >= 4 && w.startsWith(a));
    }

    private String byName(String name, boolean net) {
        String key = norm(name);
        String saved = found.getString(key, null);
        if (saved != null) return saved;
        if (!net || key.length() < 3) return "";
        try {
            String url = "";
            for (String[] r : query(name)) if (sameName(name, r[0])) {
                url = r[1];
                break;
            }
            found.edit().putString(key, url).apply();
            return url;
        } catch (IOException | JSONException e) {
            return "";
        }
    }

    private static List<String[]> query(String term) throws IOException, JSONException {
        Net.Reply r = Net.get("https://itunes.apple.com/search?entity=software&limit=12&term=" + URLEncoder.encode(term, "UTF-8"));
        if (r.code != 200) throw new IOException("HTTP " + r.code);
        JSONArray a = new JSONObject(r.text()).getJSONArray("results");
        List<String[]> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            String art = o.optString("artworkUrl512").replace("512x512bb", "256x256bb");
            if (art.startsWith("https://")) out.add(new String[]{o.optString("trackName"), art});
        }
        return out;
    }

    /** выбор картинки вручную */
    public void search(String term, Results results) {
        io.execute(() -> {
            List<String[]> out = new ArrayList<>();
            boolean error = false;
            try {
                out = query(term);
            } catch (IOException | JSONException e) {
                error = true;
            }
            List<String[]> res = out;
            boolean err = error;
            main.post(() -> results.results(res, err));
        });
    }

    private Bitmap fetch(String url, boolean net) {
        File f = new File(cache, hash(url));
        if (f.exists()) {
            Bitmap b = BitmapFactory.decodeFile(f.getPath());
            if (b != null) return b;
            f.delete();
        }
        if (!net || failed.contains(url)) return null;
        try {
            Net.Reply r = Net.get(url);
            // перенаправления между http и https HttpURLConnection сам не проходит — для картинок они не нужны
            if (r.code != 200) {
                failed.add(url);
                return null;
            }
            Bitmap b = decode(r.body);
            // значки 16×16 (и «глобус» по умолчанию) выглядят хуже буквы
            if (b == null || b.getWidth() < 32) {
                failed.add(url);
                return null;
            }
            File tmp = new File(cache, hash(url) + "." + Thread.currentThread().getId());
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(r.body); }
            if (!tmp.renameTo(f)) tmp.delete();
            return b;
        } catch (IOException e) {
            return null;     // нет интернета — попробуем в другой раз
        }
    }

    private static Bitmap decode(byte[] bytes) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        o.inSampleSize = sample(o);
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
    }

    private static int sample(BitmapFactory.Options o) {
        int sample = 1;
        while (Math.min(o.outWidth, o.outHeight) / (sample * 2) >= SIZE) sample *= 2;
        return sample;
    }

    /** картинка из галереи: обрезается до квадрата и уменьшается */
    public void saveOwn(String id, Uri uri, Done done) {
        io.execute(() -> {
            boolean ok = false;
            try {
                ContentResolver cr = context.getContentResolver();
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream in = cr.openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
                o.inSampleSize = sample(o);
                o.inJustDecodeBounds = false;
                Bitmap b;
                try (InputStream in = cr.openInputStream(uri)) { b = BitmapFactory.decodeStream(in, null, o); }
                if (b != null) {
                    int side = Math.min(b.getWidth(), b.getHeight());
                    Bitmap square = Bitmap.createBitmap(b, (b.getWidth() - side) / 2, (b.getHeight() - side) / 2, side, side);
                    Bitmap small = Bitmap.createScaledBitmap(square, SIZE, SIZE, true);
                    try (FileOutputStream out = new FileOutputStream(ownFile(id))) { ok = small.compress(Bitmap.CompressFormat.PNG, 100, out); }
                }
            } catch (IOException | RuntimeException e) {
                ok = false;
            }
            boolean res = ok;
            main.post(() -> done.done(res));
        });
    }

    public interface Done { void done(boolean ok); }

    public void removeOwn(String id) { ownFile(id).delete(); }

    private static String hash(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 16; i++) b.append(String.format("%02x", d[i]));
            return b.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
