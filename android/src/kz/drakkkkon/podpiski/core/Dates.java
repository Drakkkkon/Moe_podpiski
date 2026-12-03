package kz.drakkkkon.podpiski.core;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/** Расчёт дат списаний. Даты хранятся строками ГГГГ-ММ-ДД, как на сайте. */
public final class Dates {
    private Dates() {}

    private static final String[] OF = {"января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября", "ноября", "декабря"};
    public static final String[] MONTHS = {"Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"};

    public static LocalDate parse(String iso) {
        if (iso == null || iso.isEmpty()) return null;
        try {
            return LocalDate.parse(iso);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** первое списание не раньше today: от anchor целыми периодами, 31-е число не «съезжает» после февраля */
    public static LocalDate next(LocalDate anchor, boolean yearly, LocalDate today) {
        if (!anchor.isBefore(today)) return anchor;
        long step = yearly ? 12 : 1;
        long months = ChronoUnit.MONTHS.between(YearMonth.from(anchor), YearMonth.from(today));
        long n = months / step * step;
        LocalDate c = anchor.plusMonths(n);
        while (c.isBefore(today)) {
            n += step;
            c = anchor.plusMonths(n);
        }
        return c;
    }

    /** день списания в указанном месяце или null */
    public static LocalDate in(LocalDate anchor, LocalDate start, boolean yearly, YearMonth month) {
        if (yearly && anchor.getMonthValue() != month.getMonthValue()) return null;
        LocalDate d = month.atDay(Math.min(anchor.getDayOfMonth(), month.lengthOfMonth()));
        LocalDate from = start != null ? start : anchor;
        return d.isBefore(from) ? null : d;
    }

    public static String dayMonth(LocalDate d) { return d.getDayOfMonth() + " " + OF[d.getMonthValue() - 1]; }

    public static String full(LocalDate d) { return dayMonth(d) + " " + d.getYear(); }

    /** «сегодня», «завтра», «через 3 дн.» или пусто */
    public static String soon(LocalDate d, LocalDate today) {
        long n = ChronoUnit.DAYS.between(today, d);
        return n == 0 ? "сегодня" : n == 1 ? "завтра" : n > 1 && n <= 7 ? "через " + n + " дн." : "";
    }

    public static String plural(long n, String one, String few, String many) {
        long m = n % 100, k = n % 10;
        return m > 10 && m < 20 ? many : k == 1 ? one : k > 1 && k < 5 ? few : many;
    }
}
