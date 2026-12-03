/* Поиск подписок в SMS и уведомлениях банка.
   Всё считается на устройстве: тексты сообщений никуда не отправляются.
   PDDetect.find(messages, opts) → список найденных подписок.
   messages: [{ t: 'текст сообщения', d: миллисекунды }]  */
(function (root) {
  'use strict';
  var CATALOG = root.PD_CATALOG || (typeof require !== 'undefined' ? require('./catalog.js') : []);
  var DAY = 86400000;

  var CUR_TOK = '(₸|тг\\.?|тенге|kzt|₽|руб[а-я]*\\.?|rub|rur|\\$|usd|€|eur|евро|£|gbp|₴|uah|грн|kgs|сом|₺|try|aed|byn)';
  var NUM = '(\\d{1,3}(?:[ \\u00a0\\u202f]\\d{3})+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)';
  var RE_NUM_CUR = new RegExp(NUM + '\\s?' + CUR_TOK + '(?![a-zа-яё])', 'gi');
  var RE_CUR_NUM = new RegExp('(?:^|[^a-zа-яё])' + CUR_TOK + '\\s?' + NUM, 'gi');
  var STOP_BALANCE = /(остаток|доступно|баланс|balance|available|dostupno|ostatok|лимит)/i;
  var OK_WORDS = /(покупк|оплат|списани|платеж|платёж|снятие|purchase|payment|paid|debit|charged|charge|spent|transaction|oplata|spisanie|pokupka|подписк|subscription|автоплат|recurring)/i;
  var BAD_WORDS = /(пополнен|зачислен|поступлен|возврат|refund|cashback|кэшбэк|кешбэк|credited|deposit|отмен[ае]н|reversal|заработал|отклонен|отклонён|недостаточно|declined|failed)/i;

  function curCode(tok) {
    var t = tok.toLowerCase();
    if (/₸|тг|тенге|kzt/.test(t)) return 'KZT';
    if (/₽|руб|rub|rur/.test(t)) return 'RUB';
    if (/\$|usd/.test(t)) return 'USD';
    if (/€|eur|евро/.test(t)) return 'EUR';
    if (/£|gbp/.test(t)) return 'GBP';
    if (/₴|uah|грн/.test(t)) return 'UAH';
    if (/kgs|сом/.test(t)) return 'KGS';
    if (/₺|try/.test(t)) return 'TRY';
    if (/aed/.test(t)) return 'AED';
    if (/byn/.test(t)) return 'BYN';
    return null;
  }
  function parseNum(s) {
    s = String(s).replace(/[   ]/g, '');
    var c = s.lastIndexOf(','), p = s.lastIndexOf('.');
    if (c >= 0 && p >= 0) { var dec = Math.max(c, p); s = s.slice(0, dec).replace(/[.,]/g, '') + '.' + s.slice(dec + 1); }
    else if (c >= 0) s = /,\d{1,2}$/.test(s) ? s.replace(',', '.') : s.replace(/,/g, '');
    else if (p >= 0) s = /\.\d{1,2}$/.test(s) && s.indexOf('.') === p ? s : s.replace(/\./g, '');
    var n = parseFloat(s);
    return isFinite(n) ? n : null;
  }
  /* суммы в тексте до слов «остаток/баланс» */
  function amounts(text) {
    var m = STOP_BALANCE.exec(text), head = m ? text.slice(0, m.index) : text, out = [], r;
    RE_NUM_CUR.lastIndex = 0;
    while ((r = RE_NUM_CUR.exec(head))) { var n = parseNum(r[1]), c = curCode(r[2]); if (n && c) out.push({ a: n, c: c, i: r.index }); }
    RE_CUR_NUM.lastIndex = 0;
    while ((r = RE_CUR_NUM.exec(head))) { var n2 = parseNum(r[2]), c2 = curCode(r[1]); if (n2 && c2) out.push({ a: n2, c: c2, i: r.index }); }
    out.sort(function (x, y) { return x.i - y.i; });
    return out;
  }
  function pickAmount(list, base) {
    if (!list.length) return null;
    for (var i = 0; i < list.length; i++) if (list[i].c === base) return list[i];
    return list[0];
  }

  var aliasList = [];
  CATALOG.forEach(function (s) { s.aliases.forEach(function (a) { aliasList.push({ a: a.toLowerCase(), s: s }); }); });
  aliasList.sort(function (x, y) { return y.a.length - x.a.length; });   // длинные названия проверяем первыми
  function known(text) {
    var low = text.toLowerCase();
    for (var i = 0; i < aliasList.length; i++) {
      var al = aliasList[i].a;
      for (var at = low.indexOf(al); at >= 0; at = low.indexOf(al, at + 1)) {
        // название начинается с начала слова; короткое — только целым словом
        if (/[a-zа-яё0-9]/.test(low.charAt(at - 1))) continue;
        if (al.length <= 6 && /[a-zа-яё0-9]/.test(low.charAt(at + al.length))) continue;
        return aliasList[i].s;
      }
    }
    return null;
  }

  var NOISE = /^(покупка|оплата|списание|платеж|платёж|карта|карты|карт|kaspi|gold|red|visa|mastercard|mir|мир|остаток|доступно|баланс|purchase|payment|card|успешно|транзакция|операция|терминал|интернет|магазин|на|в|по|для|от|с|со|at|the|of|kzt|usd|eur|rub)$/i;
  function guessMerchant(text) {
    var t = text.replace(RE_NUM_CUR, ' ').replace(RE_CUR_NUM, ' ').replace(/\d{1,2}[./]\d{1,2}[./]\d{2,4}/g, ' ').replace(/\*+\d{2,4}/g, ' ').replace(/\d{1,2}:\d{2}/g, ' ');
    var words = t.split(/[\s:;,()«»"']+/).filter(function (w) { return w.length >= 3 && /[a-zа-яё]{3}/i.test(w) && !NOISE.test(w) && !OK_WORDS.test(w) && !STOP_BALANCE.test(w); });
    if (!words.length) return null;
    var name = words.slice(0, 2).join(' ');
    return { key: 'x:' + name.toLowerCase().replace(/[^a-zа-яё]/g, '').slice(0, 14), name: name.replace(/[*.]+$/, '') };
  }

  function iso(ms) { var d = new Date(ms); return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0'); }
  function median(a) { var s = a.slice().sort(function (x, y) { return x - y; }); return s[Math.floor(s.length / 2)]; }

  /* следующая дата списания после «сегодня»: от последнего списания шагами по периоду */
  function nextFrom(isoDate, period, today) {
    var p = isoDate.split('-').map(Number), y = p[0], m = p[1] - 1, d = p[2], t = today || Date.now(), guard = 0;
    function at(yy, mm) { var last = new Date(yy, mm + 1, 0).getDate(); return new Date(yy, mm, Math.min(d, last)); }
    var n = 0, cand = at(y, m);
    var step = period === 'year' ? 12 : 1;
    while (cand.getTime() < new Date(new Date(t).getFullYear(), new Date(t).getMonth(), new Date(t).getDate()).getTime() && guard++ < 600) { n += step; cand = at(y, m + n); }
    return iso(cand.getTime());
  }

  function find(messages, opts) {
    opts = opts || {};
    var base = opts.base || 'KZT', seen = {}, groups = {};
    (messages || []).forEach(function (msg) {
      var text = String(msg.t || ''), d = Number(msg.d) || 0;
      if (!text || !d) return;
      if (BAD_WORDS.test(text)) return;
      var am = pickAmount(amounts(text), base);
      if (!am) return;
      var st = known(text), hasWord = OK_WORDS.test(text);
      if (!hasWord && !st) return;
      var key, name;
      if (st) { key = st.id; name = st.name; }
      else { var g = guessMerchant(text); if (!g) return; key = g.key; name = g.name; }
      var day = iso(d), dedupe = key + '|' + day + '|' + am.a + '|' + am.c;
      if (seen[dedupe]) return;
      seen[dedupe] = 1;
      (groups[key] = groups[key] || { key: key, name: name, st: st, ch: [] }).ch.push({ ms: d, day: day, a: am.a, c: am.c });
    });

    var out = [];
    Object.keys(groups).forEach(function (k) {
      var g = groups[k], ch = g.ch.sort(function (x, y) { return x.ms - y.ms; });
      // списания в одной валюте — берём самую частую
      var cnt = {}; ch.forEach(function (x) { cnt[x.c] = (cnt[x.c] || 0) + 1; });
      var cur = Object.keys(cnt).sort(function (x, y) { return cnt[y] - cnt[x]; })[0];
      ch = ch.filter(function (x) { return x.c === cur; });
      var gaps = []; for (var i = 1; i < ch.length; i++) gaps.push((ch[i].ms - ch[i - 1].ms) / DAY);
      var monthly = gaps.filter(function (x) { return x >= 26 && x <= 35; }).length;
      var yearly = gaps.filter(function (x) { return x >= 350 && x <= 380; }).length;
      var period = null;
      if (gaps.length && monthly >= Math.max(1, Math.ceil(gaps.length * 0.5))) period = 'month';
      else if (gaps.length && yearly >= 1 && yearly >= gaps.length * 0.5) period = 'year';
      var amts = ch.map(function (x) { return x.a; }), med = median(amts);
      var stable = amts.filter(function (x) { return Math.abs(x - med) <= med * 0.2; }).length >= Math.ceil(amts.length * 0.7);

      var ok = false, conf = 'medium';
      if (g.st) { ok = true; conf = period ? 'high' : 'medium'; if (!period) period = 'month'; }
      else if (period && stable && ch.length >= 3) { ok = true; conf = 'medium'; }
      else if (period === 'year' && stable && ch.length >= 2) { ok = true; conf = 'medium'; }
      if (!ok) return;

      var first = ch[0], last = ch[ch.length - 1];
      out.push({
        key: g.key, catalogId: g.st ? g.st.id : null, name: g.name, color: g.st ? g.st.color : null, letter: g.st ? g.st.letter : null,
        cancel: g.st ? g.st.cancel : null, note: g.st ? g.st.note || '' : '',
        price: last.a, currency: cur, period: period,
        start: first.day, lastCharge: last.day, next: nextFrom(last.day, period, opts.today),
        count: ch.length, confidence: conf, priceChanged: first.a !== last.a ? first.a : null,
        history: ch.slice(-24).map(function (x) { return { d: x.day, a: x.a }; })
      });
    });
    out.sort(function (a, b) { return (b.confidence === 'high') - (a.confidence === 'high') || a.next.localeCompare(b.next); });
    return out;
  }

  var API = { match: known, find: find, nextFrom: nextFrom, parseNum: parseNum, iso: iso };
  root.PDDetect = API;
  if (typeof module !== 'undefined') module.exports = API;
})(typeof window !== 'undefined' ? window : globalThis);
