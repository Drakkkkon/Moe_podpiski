package kz.drakkkkon.podpiski.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Все данные пользователя. Формат совпадает с сайтом, поэтому синхронизация общая. */
public final class Data {
    public final List<Sub> subs = new ArrayList<>();
    /** удалённые подписки: id → когда удалили */
    public final Map<String, Long> deleted = new LinkedHashMap<>();
    /** курсы к тенге */
    public final Map<String, Double> rates = new LinkedHashMap<>();
    public long ratesUpdated;

    public Data() {
        String[] c = {"USD", "EUR", "RUB", "GBP", "UAH", "KGS", "TRY", "AED", "BYN"};
        double[] v = {500, 550, 6, 650, 12, 6, 15, 136, 160};
        for (int i = 0; i < c.length; i++) rates.put(c[i], v[i]);
    }

    public static Data parse(String json) throws JSONException {
        return from(new JSONObject(json));
    }

    private static Data from(JSONObject o) throws JSONException {
        Data d = new Data();
        JSONArray a = o.optJSONArray("subs");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && !x.optString("id").isEmpty() && !x.optString("name").isEmpty()) d.subs.add(new Sub(x));
        }
        JSONObject del = o.optJSONObject("del");
        if (del != null) for (Iterator<String> it = del.keys(); it.hasNext(); ) {
            String k = it.next();
            d.deleted.put(k, del.optLong(k));
        }
        JSONObject r = o.optJSONObject("rates");
        if (r != null) for (Iterator<String> it = r.keys(); it.hasNext(); ) {
            String k = it.next();
            double v = r.optDouble(k, 0);
            if (v > 0 && !Double.isInfinite(v)) d.rates.put(k, v);
        }
        d.ratesUpdated = o.optLong("ru");
        return d;
    }

    public JSONObject toJson() {
        try {
            JSONArray a = new JSONArray();
            for (Sub s : subs) a.put(s.json);
            JSONObject del = new JSONObject();
            for (Map.Entry<String, Long> e : deleted.entrySet()) del.put(e.getKey(), (long) e.getValue());
            JSONObject r = new JSONObject();
            for (Map.Entry<String, Double> e : rates.entrySet()) r.put(e.getKey(), (double) e.getValue());
            return new JSONObject().put("subs", a).put("del", del).put("rates", r).put("ru", ratesUpdated);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String toString() { return toJson().toString(); }

    /** независимая копия */
    public Data copy() {
        try {
            return parse(toString());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    public Sub byId(String id) {
        for (Sub s : subs) if (s.id().equals(id)) return s;
        return null;
    }

    public void put(Sub sub) {
        deleted.remove(sub.id());
        for (int i = 0; i < subs.size(); i++) if (subs.get(i).id().equals(sub.id())) {
            subs.set(i, sub);
            return;
        }
        subs.add(sub);
    }

    public void remove(String id, long when) {
        for (int i = subs.size() - 1; i >= 0; i--) if (subs.get(i).id().equals(id)) subs.remove(i);
        deleted.put(id, when);
    }

    /** слияние двух копий: у каждой подписки побеждает более свежая правка, удаления не воскресают */
    public static Data merge(Data local, Data remote) {
        Data l = local.copy(), r = remote.copy(), out = new Data();
        out.deleted.putAll(l.deleted);
        for (Map.Entry<String, Long> e : r.deleted.entrySet()) {
            Long old = out.deleted.get(e.getKey());
            out.deleted.put(e.getKey(), old == null ? e.getValue() : Math.max(old, e.getValue()));
        }
        Map<String, Sub> map = new TreeMap<>();
        List<Sub> both = new ArrayList<>(l.subs);
        both.addAll(r.subs);
        for (Sub s : both) {
            Sub c = map.get(s.id());
            if (c == null || s.updated() > c.updated()) map.put(s.id(), s);
        }
        for (Sub s : map.values()) {
            Long del = out.deleted.get(s.id());
            if (del == null || del <= s.updated()) out.subs.add(s);
        }
        Data newer = r.ratesUpdated > l.ratesUpdated ? r : l;
        out.rates.putAll(newer.rates);
        out.ratesUpdated = newer.ratesUpdated;
        return out;
    }

    /** строка для сравнения копий: не зависит от порядка полей и подписок */
    public String canonical() {
        JSONObject o = toJson();
        List<Sub> sorted = new ArrayList<>(subs);
        Collections.sort(sorted, (a, b) -> a.id().compareTo(b.id()));
        StringBuilder sb = new StringBuilder();
        for (Sub s : sorted) canon(s.json, sb);
        canon(o.opt("del"), sb);
        canon(o.opt("rates"), sb);
        return sb.append(ratesUpdated).toString();
    }

    private static void canon(Object v, StringBuilder sb) {
        if (v instanceof JSONObject) {
            JSONObject o = (JSONObject) v;
            Map<String, Object> keys = new TreeMap<>();
            for (Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                keys.put(k, o.opt(k));
            }
            sb.append('{');
            for (Map.Entry<String, Object> e : keys.entrySet()) {
                sb.append(JSONObject.quote(e.getKey())).append(':');
                canon(e.getValue(), sb);
            }
            sb.append('}');
        } else if (v instanceof JSONArray) {
            JSONArray a = (JSONArray) v;
            sb.append('[');
            for (int i = 0; i < a.length(); i++) canon(a.opt(i), sb);
            sb.append(']');
        } else if (v instanceof Number) {
            sb.append(((Number) v).doubleValue()).append(',');
        } else {
            sb.append(JSONObject.quote(String.valueOf(v))).append(',');
        }
    }

    // ---------- итоги ----------
    public List<Sub> active(LocalDate today) {
        List<Sub> out = new ArrayList<>();
        for (Sub s : subs) if (!s.cancelled()) out.add(s);
        Collections.sort(out, (a, b) -> a.next(today).compareTo(b.next(today)));
        return out;
    }

    public List<Sub> cancelled() {
        List<Sub> out = new ArrayList<>();
        for (Sub s : subs) if (s.cancelled()) out.add(s);
        return out;
    }

    public double toTenge(double amount, String currency) {
        if ("KZT".equals(currency)) return amount;
        Double r = rates.get(currency);
        return r == null ? 0 : amount * r;
    }

    public double perMonth(Sub s) { return toTenge(s.price(), s.currency()) / (s.yearly() ? 12 : 1); }

    public double perYear(Sub s) { return toTenge(s.price(), s.currency()) * (s.yearly() ? 1 : 12); }

    /** сколько ещё спишется с today до конца этого месяца */
    public double leftThisMonth(LocalDate today) {
        double sum = 0;
        YearMonth m = YearMonth.from(today);
        for (Sub s : active(today)) if (YearMonth.from(s.next(today)).equals(m)) sum += toTenge(s.price(), s.currency());
        return sum;
    }
}
