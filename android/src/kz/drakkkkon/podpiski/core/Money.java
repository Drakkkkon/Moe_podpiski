package kz.drakkkkon.podpiski.core;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class Money {
    private Money() {}

    public static final Map<String, String> SYMBOLS = new LinkedHashMap<>();
    static {
        String[][] s = {{"KZT", "₸"}, {"USD", "$"}, {"EUR", "€"}, {"RUB", "₽"}, {"GBP", "£"}, {"UAH", "₴"},
                {"KGS", "сом"}, {"TRY", "₺"}, {"AED", "AED"}, {"BYN", "BYN"}};
        for (String[] p : s) SYMBOLS.put(p[0], p[1]);
    }

    /** «4 490,00», «1,234.50», «1.234,50», «2290.00» → число; null, если это не число */
    public static Double parse(String raw) {
        if (raw == null) return null;
        String s = raw.replaceAll("[\\s\\u00a0\\u202f\\u2009]", "");
        int c = s.lastIndexOf(','), p = s.lastIndexOf('.');
        if (c >= 0 && p >= 0) {
            int dec = Math.max(c, p);
            s = s.substring(0, dec).replaceAll("[.,]", "") + "." + s.substring(dec + 1);
        } else if (c >= 0) {
            s = s.indexOf(',') == c && s.matches(".*,\\d{1,2}$") ? s.replace(',', '.') : s.replace(",", "");
        } else if (p >= 0) {
            if (!(s.indexOf('.') == p && s.matches(".*\\.\\d{1,2}$"))) s = s.replace(".", "");
        }
        if (!s.matches("\\d+(\\.\\d+)?")) return null;
        double v = Double.parseDouble(s);
        return Double.isInfinite(v) ? null : v;
    }

    /** число с пробелами между тысячами, копейки только когда есть */
    public static String number(double n) {
        long cents = Math.round(n * 100);
        long whole = cents / 100, rest = Math.abs(cents % 100);
        String s = String.format(Locale.US, "%,d", whole).replace(',', ' ');
        return rest == 0 ? s : s + String.format(Locale.US, ".%02d", rest);
    }

    public static String format(double n, String currency) {
        String sym = SYMBOLS.get(currency == null ? "KZT" : currency);
        return number(n) + " " + (sym == null ? currency : sym);
    }
}
