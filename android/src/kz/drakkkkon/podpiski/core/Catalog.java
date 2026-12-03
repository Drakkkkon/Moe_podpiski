package kz.drakkkkon.podpiski.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Известные сервисы. Источник один — catalog.js сайта, при сборке он превращается в assets/catalog.json. */
public final class Catalog {
    public static final class Service {
        public String id, name, letter, color, cancel, note, domain, icon;
        public int popular;
        final List<String> aliases = new ArrayList<>();
    }

    private static final class Alias {
        final String text; final Service service;
        Alias(String text, Service service) { this.text = text; this.service = service; }
    }

    private final List<Service> all = new ArrayList<>();
    private final List<Alias> aliases = new ArrayList<>();

    public Catalog(String json) {
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Service s = new Service();
                s.id = o.getString("id");
                s.name = o.getString("name");
                s.letter = o.optString("letter", s.name.substring(0, 1));
                s.color = o.optString("color", "#5A7BB0");
                s.cancel = o.isNull("cancel") ? "" : o.optString("cancel", "");
                s.note = o.optString("note", "");
                s.domain = o.optString("domain", "");
                s.icon = o.optString("icon", "");
                s.popular = o.optInt("popular", 0);
                JSONArray al = o.getJSONArray("aliases");
                for (int j = 0; j < al.length(); j++) {
                    String t = al.getString(j).toLowerCase(Locale.ROOT);
                    s.aliases.add(t);
                    aliases.add(new Alias(t, s));
                }
                all.add(s);
            }
        } catch (JSONException e) {
            throw new IllegalStateException("catalog.json", e);
        }
        // длинные названия проверяем первыми
        Collections.sort(aliases, (x, y) -> y.text.length() - x.text.length());
    }

    public List<Service> all() { return all; }

    /** десять популярных сервисов с проверенными ссылками отмены, по порядку */
    public List<Service> popular() {
        List<Service> out = new ArrayList<>();
        for (Service s : all) if (s.popular > 0) out.add(s);
        Collections.sort(out, (x, y) -> x.popular - y.popular);
        return out;
    }

    public Service byId(String id) {
        for (Service s : all) if (s.id.equals(id)) return s;
        return null;
    }

    /** сервис, упомянутый в тексте (SMS или название подписки); null — незнакомый */
    public Service match(String text) {
        if (text == null) return null;
        String low = text.toLowerCase(Locale.ROOT);
        for (Alias al : aliases) {
            for (int at = low.indexOf(al.text); at >= 0; at = low.indexOf(al.text, at + 1)) {
                // название начинается с начала слова: «max.com» не должен находиться в «climax.com»
                if (at > 0 && Character.isLetterOrDigit(low.charAt(at - 1))) continue;
                // короткие названия — только целым словом, иначе «activ» нашёлся бы в «activation»
                int end = at + al.text.length();
                if (al.text.length() <= 6 && end < low.length() && Character.isLetterOrDigit(low.charAt(end))) continue;
                return al.service;
            }
        }
        return null;
    }
}
