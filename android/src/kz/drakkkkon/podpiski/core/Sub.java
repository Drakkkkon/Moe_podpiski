package kz.drakkkkon.podpiski.core;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;

/** Одна подписка. Поля те же, что у сайта; незнакомые поля сохраняются как есть. */
public final class Sub {
    public final JSONObject json;

    public Sub(JSONObject json) { this.json = json; }

    public String id() { return json.optString("id"); }
    public String name() { return json.optString("name"); }
    public double price() { double p = json.optDouble("price", 0); return Double.isNaN(p) || Double.isInfinite(p) ? 0 : p; }
    public String currency() { return text("currency", "KZT"); }
    public boolean yearly() { return "year".equals(json.optString("period")); }
    public String text(String key) { return text(key, ""); }
    public long updated() { return json.optLong("u"); }
    public boolean cancelled() { return !text("cancelled").isEmpty(); }
    public double priceChanged() { double p = json.optDouble("priceChanged", 0); return Double.isNaN(p) ? 0 : p; }
    public LocalDate start() { return Dates.parse(text("start")); }

    private String text(String key, String def) {
        if (json.isNull(key)) return def;
        String v = json.optString(key, def);
        return v.isEmpty() ? def : v;
    }

    /** дата, от которой считаются списания; если её нет или она испорчена — сегодня */
    public LocalDate anchor(LocalDate today) {
        LocalDate a = Dates.parse(text("anchor"));
        return a != null ? a : today;
    }

    public LocalDate next(LocalDate today) { return Dates.next(anchor(today), yearly(), today); }

    public Sub set(String key, Object value) {
        try {
            if (value == null) json.remove(key); else json.put(key, value);
        } catch (JSONException e) {
            throw new IllegalArgumentException(key, e);
        }
        return this;
    }

    public Sub copy() {
        try {
            return new Sub(new JSONObject(json.toString()));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** сервис из каталога: по сохранённому id или по названию */
    public Catalog.Service service(Catalog c) {
        Catalog.Service s = c.byId(text("catalogId"));
        return s != null ? s : c.match(name());
    }

    /** ссылка отмены: своя, а если пусто — из каталога */
    public String cancelUrl(Catalog c) {
        String own = Links.safe(text("cancel"));
        if (!own.isEmpty()) return own;
        Catalog.Service s = service(c);
        return s == null ? "" : Links.safe(s.cancel);
    }
}
