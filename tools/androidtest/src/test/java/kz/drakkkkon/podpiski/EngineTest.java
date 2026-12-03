package kz.drakkkkon.podpiski;

import static org.junit.Assert.*;

import kz.drakkkkon.podpiski.core.*;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class EngineTest {
    static final ZoneId Z = ZoneId.of("Asia/Almaty");
    Catalog catalog;
    Detector detector;

    static String asset(String n) throws Exception {
        try (InputStream in = RuntimeEnvironment.getApplication().getAssets().open(n)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int k; (k = in.read(b)) > 0; ) o.write(b, 0, k);
            return o.toString("UTF-8");
        }
    }

    @Before
    public void up() throws Exception {
        catalog = new Catalog(asset("catalog.json"));
        detector = new Detector(catalog, Z);
    }

    static Detector.Message m(String t, int y, int mo, int d) {
        return new Detector.Message(t, LocalDate.of(y, mo, d).atTime(12, 0).atZone(Z).toInstant().toEpochMilli());
    }

    static Detector.Found by(List<Detector.Found> r, String name) {
        for (Detector.Found f : r) if (f.name.equals(name)) return f;
        throw new AssertionError("нет " + name);
    }

    @Test
    public void detectsSameAsSite() {
        List<Detector.Message> l = new ArrayList<>();
        int[][] nf = {{7, 3990}, {8, 3990}, {9, 4490}, {10, 4490}, {11, 4490}};
        for (int[] x : nf) l.add(m("Покупка: " + x[1] / 1000 + " " + String.format("%03d", x[1] % 1000) + ",00 ₸. NETFLIX.COM. Доступно: 150 000,00 ₸", 2026, x[0], 8));
        for (int mo = 9; mo <= 11; mo++) l.add(m("Oplata 2290.00 KZT SPOTIFY P3A12 Dostupno: 98 000.00 KZT", 2026, mo, 11));
        l.add(m("Purchase 11.99 USD (5 990 KZT) GOOGLE *YouTubePremium. Balance 40 000 KZT", 2026, 11, 19));
        l.add(m("Списание 2 190 ₸ Telegram Premium. Остаток 12 345 ₸", 2026, 11, 5));
        for (int mo = 9; mo <= 11; mo++) l.add(m("Оплата 12000 ₸ FITNESS PLANET ALMATY. Остаток 5 000 ₸", 2026, mo, 28));
        l.add(m("Покупка: 8 500 ₸. MAGNUM CASH&CARRY. Остаток: 90 000 ₸", 2026, 11, 2));
        l.add(m("Покупка: 7 200 ₸. MAGNUM CASH&CARRY. Остаток: 80 000 ₸", 2026, 11, 9));
        l.add(m("Пополнение 50 000 ₸ на карту. Остаток 130 000 ₸", 2026, 11, 10));
        l.add(m("Возврат 4 490 ₸ NETFLIX.COM", 2026, 11, 12));
        l.add(m("Отклонено: недостаточно средств 4 490 ₸ NETFLIX.COM", 2026, 11, 13));
        l.add(m("Ваш баланс 150 000 ₸", 2026, 11, 13));
        l.add(m("Покупка: 4 490,00 ₸. NETFLIX.COM. Доступно: 150 000,00 ₸", 2026, 11, 8));
        List<Detector.Found> r = detector.find(l);
        assertEquals(5, r.size());
        Detector.Found n = by(r, "Netflix");
        assertEquals(5, n.count);
        assertEquals(4490, n.price, 0);
        assertEquals(3990, n.priceChanged, 0);
        assertEquals(LocalDate.of(2026, 7, 8), n.start);
        assertTrue(n.sure);
        assertEquals(2290, by(r, "Spotify").price, 0);
        Detector.Found y = by(r, "YouTube Premium");
        assertEquals("KZT", y.currency);
        assertEquals(5990, y.price, 0);
        assertFalse(by(r, "Telegram Premium").sure);
        assertEquals(12000, by(r, "FITNESS PLANET").price, 0);
    }

    @Test
    public void ignoresGarbage() {
        List<Detector.Message> l = new ArrayList<>();
        for (String s : new String[]{"", "₸", "Оплата ₸", "Код 1234", "Покупка 0 ₸ NETFLIX", "Оплата 999999999999999999999999 ₸ X",
                "((( Покупка 100 ₸ ***", "Activation payment 500 KZT"}) l.add(m(s, 2026, 11, 1));
        l.add(new Detector.Message(null, 5));
        for (Detector.Found f : detector.find(l)) assertNotEquals("kcell", f.catalogId);
    }

    @Test
    public void pastedText() {
        List<Detector.Message> l = detector.fromText("Покупка 4490 ₸ NETFLIX 08.11.2026\n\n2026-10-08 Покупка 4490 ₸ NETFLIX\nПокупка 45.13.2026 100 ₸ SPOTIFY\nсумма 3.12.50", LocalDate.of(2026, 12, 4));
        assertEquals(4, l.size());
        List<Detector.Found> r = detector.find(l);
        assertEquals(LocalDate.of(2026, 10, 8), by(r, "Netflix").start);
        assertEquals(LocalDate.of(2026, 12, 4), by(r, "Spotify").start);
    }

    @Test
    public void catalog() {
        assertEquals("netflix", catalog.match("NETFLIX.COM").id);
        assertEquals("apple", catalog.match("APPLE.COM/BILL").id);
        assertEquals("youtube", catalog.match("GOOGLE*YouTubePremium").id);
        assertNull(catalog.match("Activation fee"));
        assertNull(catalog.match("climax.com"));
        assertNull(catalog.match("Фитнес"));
        assertEquals(10, catalog.popular().size());
        for (Catalog.Service s : catalog.popular()) {
            assertTrue(s.name, s.cancel.startsWith("https://"));
            assertEquals(s.name, s.cancel, Links.safe(s.cancel));
            assertFalse(s.name, s.domain.isEmpty());
        }
        for (Catalog.Service s : catalog.all()) assertNotNull(s.name, catalog.match(s.name.split(" \\(")[0]) == null && s.popular > 0 ? null : s);
        for (Catalog.Service s : catalog.popular()) assertEquals(s.name, s.id, catalog.match(s.name).id);
    }

    @Test
    public void datesAndMoney() {
        assertEquals(LocalDate.of(2026, 2, 28), Dates.next(LocalDate.of(2026, 1, 31), false, LocalDate.of(2026, 2, 10)));
        assertEquals(LocalDate.of(2026, 3, 31), Dates.next(LocalDate.of(2026, 1, 31), false, LocalDate.of(2026, 3, 1)));
        assertEquals(LocalDate.of(2027, 2, 28), Dates.next(LocalDate.of(2024, 2, 29), true, LocalDate.of(2026, 3, 1)));
        assertEquals(LocalDate.of(2026, 12, 4), Dates.next(LocalDate.of(2020, 1, 4), false, LocalDate.of(2026, 12, 4)));
        assertEquals(LocalDate.of(2027, 5, 1), Dates.next(LocalDate.of(2027, 5, 1), false, LocalDate.of(2026, 12, 4)));
        assertNull(Dates.in(LocalDate.of(2026, 12, 10), null, false, YearMonth.of(2026, 11)));
        assertEquals(LocalDate.of(2026, 11, 10), Dates.in(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 1, 1), false, YearMonth.of(2026, 11)));
        assertNull(Dates.in(LocalDate.of(2026, 3, 1), null, true, YearMonth.of(2027, 4)));
        assertEquals(4490, Money.parse("4 490,00"), 0);
        assertEquals(1234.5, Money.parse("1,234.50"), 0);
        assertEquals(1234.5, Money.parse("1.234,50"), 0);
        assertEquals(2290, Money.parse("2290.00"), 0);
        assertNull(Money.parse("abc"));
        assertNull(Money.parse(""));
        assertNull(Money.parse("."));
        assertEquals("4 490 ₸", Money.format(4490, "KZT"));
        assertEquals("11.99 $", Money.format(11.99, "USD"));
        assertEquals("", Links.safe("javascript:alert(1)"));
        assertEquals("", Links.safe("file:///etc/passwd"));
        assertEquals("https://netflix.com/x", Links.safe("netflix.com/x"));
    }

    static Sub sub(String id, long u, String name) throws Exception {
        return new Sub(new JSONObject().put("id", id).put("name", name).put("price", 100).put("u", u).put("extra", "keep"));
    }

    @Test
    public void merge() throws Exception {
        Data a = new Data(), b = new Data();
        a.put(sub("1", 10, "старое"));
        b.put(sub("1", 20, "новое"));
        a.put(sub("2", 10, "только тут"));
        a.put(sub("3", 10, "удалено там"));
        b.remove("3", 15);
        b.put(sub("4", 30, "правили после удаления"));
        a.deleted.put("4", 25L);
        b.rates.put("USD", 480.0);
        b.ratesUpdated = 5;
        Data r = Data.merge(a, b);
        assertEquals("новое", r.byId("1").name());
        assertNotNull(r.byId("2"));
        assertNull(r.byId("3"));
        assertNotNull(r.byId("4"));
        assertEquals("keep", r.byId("2").json.getString("extra"));
        assertEquals(480, r.rates.get("USD"), 0);
        assertEquals(r.canonical(), Data.merge(r, Data.parse(r.toString())).canonical());
        assertEquals(r.canonical(), Data.merge(b, a).canonical());
        // чтение данных сайта и мусора
        Data w = Data.parse("{\"subs\":[null,{\"id\":\"\"},{\"id\":\"x\",\"name\":\"N\",\"price\":\"abc\",\"anchor\":\"ерунда\",\"priceChanged\":null}],\"del\":null}");
        assertEquals(1, w.subs.size());
        assertEquals(0, w.subs.get(0).price(), 0);
        assertEquals(LocalDate.of(2026, 1, 1), w.subs.get(0).next(LocalDate.of(2026, 1, 1)));
        assertEquals(0, w.perMonth(w.subs.get(0)), 0);
    }
}
