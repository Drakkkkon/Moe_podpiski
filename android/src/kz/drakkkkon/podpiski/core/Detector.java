package kz.drakkkkon.podpiski.core;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Поиск подписок в SMS и уведомлениях банка. Всё считается на телефоне. */
public final class Detector {
    public static final class Message {
        final String text; final long time;
        public Message(String text, long time) { this.text = text; this.time = time; }
    }

    public static final class Found {
        public String catalogId = "", name, currency, period = "month";
        public double price, priceChanged;
        public LocalDate start, last;
        public int count;
        public boolean sure;
    }

    private static final class Amount {
        final double value; final String currency; final int at;
        Amount(double value, String currency, int at) { this.value = value; this.currency = currency; this.at = at; }
    }

    private static final class Charge {
        final LocalDate day; final long time; final double amount; final String currency;
        Charge(LocalDate day, long time, double amount, String currency) { this.day = day; this.time = time; this.amount = amount; this.currency = currency; }
    }

    private static final class Group {
        Catalog.Service service; String name;
        final List<Charge> charges = new ArrayList<>();
    }

    private static final int F = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String CUR = "(₸|тг\\.?|тенге|kzt|₽|руб[а-я]*\\.?|rub|rur|\\$|usd|€|eur|евро|£|gbp|₴|uah|грн|kgs|сом|₺|try|aed|byn)";
    private static final String NUM = "(\\d{1,3}(?:[ ]\\d{3})+(?:[.,]\\d{1,2})?|\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)";
    private static final Pattern NUM_CUR = Pattern.compile(NUM + "\\s?" + CUR + "(?![a-zа-яё])", F);
    private static final Pattern CUR_NUM = Pattern.compile("(?:^|[^a-zа-яё])" + CUR + "\\s?" + NUM, F);
    private static final Pattern BALANCE = Pattern.compile("(остаток|доступно|баланс|balance|available|dostupno|ostatok|лимит)", F);
    private static final Pattern PAYMENT = Pattern.compile("(покупк|оплат|списани|платеж|платёж|снятие|purchase|payment|paid|debit|charged|charge|spent|transaction|oplata|spisanie|pokupka|подписк|subscription|автоплат|recurring)", F);
    private static final Pattern NOT_PAYMENT = Pattern.compile("(пополнен|зачислен|поступлен|возврат|refund|cashback|кэшбэк|кешбэк|credited|deposit|отмен[ае]н|reversal|заработал|отклонен|отклонён|недостаточно|declined|failed)", F);
    private static final Pattern NOISE = Pattern.compile("^(покупка|оплата|списание|платеж|платёж|карта|карты|карт|kaspi|gold|red|visa|mastercard|mir|мир|остаток|доступно|баланс|purchase|payment|card|успешно|транзакция|операция|терминал|интернет|магазин|на|в|по|для|от|с|со|at|the|of|kzt|usd|eur|rub)$", F);

    private final Catalog catalog;
    private final ZoneId zone;

    public Detector(Catalog catalog, ZoneId zone) { this.catalog = catalog; this.zone = zone; }

    private static String currencyOf(String token) {
        String t = token.toLowerCase(Locale.ROOT);
        if (t.matches(".*(₸|тг|тенге|kzt).*")) return "KZT";
        if (t.matches(".*(₽|руб|rub|rur).*")) return "RUB";
        if (t.matches(".*(\\$|usd).*")) return "USD";
        if (t.matches(".*(€|eur|евро).*")) return "EUR";
        if (t.matches(".*(£|gbp).*")) return "GBP";
        if (t.matches(".*(₴|uah|грн).*")) return "UAH";
        if (t.matches(".*(kgs|сом).*")) return "KGS";
        if (t.matches(".*(₺|try).*")) return "TRY";
        if (t.contains("aed")) return "AED";
        if (t.contains("byn")) return "BYN";
        return null;
    }

    private static void collect(Matcher m, int numberGroup, int currencyGroup, List<Amount> out) {
        while (m.find()) {
            Double v = Money.parse(m.group(numberGroup));
            String c = currencyOf(m.group(currencyGroup));
            if (v != null && v > 0 && c != null) out.add(new Amount(v, c, m.start()));
        }
    }

    /** сумма списания: ищется до слов «остаток/баланс», тенге в приоритете */
    private static Amount amount(String text) {
        Matcher bal = BALANCE.matcher(text);
        String head = bal.find() ? text.substring(0, bal.start()) : text;
        List<Amount> list = new ArrayList<>();
        collect(NUM_CUR.matcher(head), 1, 2, list);
        collect(CUR_NUM.matcher(head), 2, 1, list);
        Collections.sort(list, (a, b) -> a.at - b.at);
        for (Amount a : list) if (a.currency.equals("KZT")) return a;
        return list.isEmpty() ? null : list.get(0);
    }

    private static String merchant(String text) {
        String t = NUM_CUR.matcher(text).replaceAll(" ");
        t = CUR_NUM.matcher(t).replaceAll(" ").replaceAll("\\d{1,2}[./]\\d{1,2}[./]\\d{2,4}", " ").replaceAll("\\*+\\d{2,4}", " ").replaceAll("\\d{1,2}:\\d{2}", " ");
        StringBuilder name = new StringBuilder();
        int n = 0;
        for (String w : t.split("[\\s:;,()«»\"']+")) {
            if (w.length() < 3 || !w.matches("(?iu).*\\p{L}{3}.*") || NOISE.matcher(w).find() || PAYMENT.matcher(w).find() || BALANCE.matcher(w).find()) continue;
            if (n++ > 0) name.append(' ');
            name.append(w);
            if (n == 2) break;
        }
        String s = name.toString().replaceAll("[*.\\-]+$", "");
        return s.isEmpty() ? null : s;
    }

    public List<Found> find(List<Message> messages) {
        Set<String> seen = new HashSet<>();
        Map<String, Group> groups = new LinkedHashMap<>();
        for (Message msg : messages) {
            if (msg.text == null || msg.time <= 0) continue;
            String text = msg.text.replaceAll("[\\u00a0\\u202f\\u2009\\r\\n\\t]", " ");
            if (NOT_PAYMENT.matcher(text).find()) continue;
            Amount am = amount(text);
            if (am == null) continue;
            Catalog.Service st = catalog.match(text);
            if (st == null && !PAYMENT.matcher(text).find()) continue;
            String key, name;
            if (st != null) {
                key = st.id;
                name = st.name;
            } else {
                name = merchant(text);
                if (name == null) continue;
                String k = name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}]", "");
                key = "x:" + k.substring(0, Math.min(14, k.length()));
            }
            LocalDate day = Instant.ofEpochMilli(msg.time).atZone(zone).toLocalDate();
            // SMS и пуш об одной покупке — это одно списание
            if (!seen.add(key + "|" + day + "|" + am.value + "|" + am.currency)) continue;
            Group g = groups.get(key);
            if (g == null) {
                g = new Group();
                g.service = st;
                g.name = name;
                groups.put(key, g);
            }
            g.charges.add(new Charge(day, msg.time, am.value, am.currency));
        }

        List<Found> out = new ArrayList<>();
        for (Group g : groups.values()) {
            Found f = judge(g);
            if (f != null) out.add(f);
        }
        Collections.sort(out, (a, b) -> a.sure != b.sure ? (a.sure ? -1 : 1) : a.name.compareToIgnoreCase(b.name));
        return out;
    }

    private Found judge(Group g) {
        List<Charge> all = g.charges;
        Collections.sort(all, (a, b) -> Long.compare(a.time, b.time));
        Map<String, Integer> count = new LinkedHashMap<>();
        for (Charge c : all) count.put(c.currency, count.containsKey(c.currency) ? count.get(c.currency) + 1 : 1);
        String currency = all.get(0).currency;
        for (Map.Entry<String, Integer> e : count.entrySet()) if (e.getValue() > count.get(currency)) currency = e.getKey();
        List<Charge> ch = new ArrayList<>();
        for (Charge c : all) if (c.currency.equals(currency)) ch.add(c);

        int gaps = ch.size() - 1, monthly = 0, yearly = 0;
        for (int i = 1; i < ch.size(); i++) {
            long d = ChronoUnit.DAYS.between(ch.get(i - 1).day, ch.get(i).day);
            if (d >= 26 && d <= 35) monthly++;
            if (d >= 350 && d <= 380) yearly++;
        }
        String period = null;
        if (gaps > 0 && monthly >= Math.max(1, (gaps + 1) / 2)) period = "month";
        else if (gaps > 0 && yearly >= 1 && yearly * 2 >= gaps) period = "year";

        double[] amounts = new double[ch.size()];
        for (int i = 0; i < ch.size(); i++) amounts[i] = ch.get(i).amount;
        java.util.Arrays.sort(amounts);
        double median = amounts[amounts.length / 2];
        int close = 0;
        for (double a : amounts) if (Math.abs(a - median) <= median * 0.2) close++;
        boolean stable = close >= Math.ceil(amounts.length * 0.7);

        // незнакомый получатель считается подпиской только по повторам
        if (g.service == null && !(period != null && stable && (ch.size() >= 3 || period.equals("year")))) return null;

        Charge first = ch.get(0), last = ch.get(ch.size() - 1);
        Found f = new Found();
        f.name = g.name;
        if (g.service != null) f.catalogId = g.service.id;
        f.sure = g.service != null && period != null;
        f.period = period != null ? period : "month";
        f.price = last.amount;
        f.currency = currency;
        f.start = first.day;
        f.last = last.day;
        f.count = ch.size();
        f.priceChanged = first.amount != last.amount ? first.amount : 0;
        return f;
    }

    private static final Pattern ISO_DATE = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})");
    private static final Pattern DOT_DATE = Pattern.compile("(?<![\\d.,])(\\d{1,2})[./](\\d{1,2})[./](\\d{4}|\\d{2})(?![\\d])");

    /** вставленный текст: каждое сообщение на своей строке, дата берётся из строки, иначе сегодняшняя */
    public List<Message> fromText(String pasted, LocalDate today) {
        List<Message> out = new ArrayList<>();
        for (String line : pasted.split("\\n+")) {
            if (line.trim().isEmpty()) continue;
            LocalDate d = null;
            Matcher m = ISO_DATE.matcher(line);
            try {
                if (m.find()) d = LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
                else {
                    m = DOT_DATE.matcher(line);
                    if (m.find()) {
                        int y = Integer.parseInt(m.group(3));
                        d = LocalDate.of(y < 100 ? y + 2000 : y, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
                    }
                }
            } catch (java.time.DateTimeException ignored) {
                d = null;
            }
            if (d == null) d = today;
            out.add(new Message(line, d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()));
        }
        return out;
    }
}
