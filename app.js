/* Мое_подписки: учёт ежемесячных подписок, автопоиск по SMS и аккаунт Firebase (общий для сайтов Drakkkkon) */
(function () {
  'use strict';
  var VERSION = '1.1.0';
  var KEY = 'podpiski.v1';
  var D = window.PDDetect, CAT = window.PD_CATALOG || [];
  var native = window.SubsApp || null;                 // мост Android (есть только в приложении)
  var MON = ['января', 'февраля', 'марта', 'апреля', 'мая', 'июня', 'июля', 'августа', 'сентября', 'октября', 'ноября', 'декабря'];
  var MON0 = ['Январь', 'Февраль', 'Март', 'Апрель', 'Май', 'Июнь', 'Июль', 'Август', 'Сентябрь', 'Октябрь', 'Ноябрь', 'Декабрь'];
  var SYM = { KZT: '₸', USD: '$', EUR: '€', RUB: '₽', GBP: '£', UAH: '₴', KGS: 'сом', TRY: '₺', AED: 'AED', BYN: 'BYN' };
  var PALETTE = ['#2B7FBF', '#C0283A', '#1DA45A', '#5A7BB0', '#E0452B', '#7A4FD0', '#6B756F', '#E0A02B', '#10A37F', '#D6405A'];
  var DEF_RATES = { USD: 500, EUR: 550, RUB: 6, GBP: 650, UAH: 12, KGS: 6, TRY: 15, AED: 136, BYN: 160 };
  var UPDATE_URL = 'https://drakkkkon.github.io/maymani/updates/podpiski.json';

  var IC = {
    home: '<path d="M4 11l8-7 8 7M5 10v10h14V10"/>', cal: '<path d="M4 6h16v14H4zM4 10h16M8 3v5M16 3v5"/>', add: '<path d="M12 5v14M5 12h14"/>',
    back: '<path d="M15 5l-7 7 7 7"/>', next: '<path d="M9 5l7 7-7 7"/>', ext: '<path d="M14 4h6v6M20 4l-9 9M18 14v6H4V6h6"/>',
    check: '<path d="M5 12l5 5 9-10"/>', card: '<path d="M3 6h18v12H3zM3 10h18"/>', user: '<path d="M12 12a4 4 0 100-8 4 4 0 000 8zM4 21c0-4 3.6-6 8-6s8 2 8 6"/>',
    gear: '<path d="M12 15a3 3 0 100-6 3 3 0 000 6zM19 12l2-1-2-4-2 1a7 7 0 00-2-1l-.5-2h-4L10 7a7 7 0 00-2 1L6 7 4 11l2 1a7 7 0 000 2l-2 1 2 4 2-1a7 7 0 002 1l.5 2h4l.5-2a7 7 0 002-1l2 1 2-4-2-1a7 7 0 000-2z"/>',
    scan: '<path d="M4 8V5a1 1 0 011-1h3M16 4h3a1 1 0 011 1v3M20 16v3a1 1 0 01-1 1h-3M8 20H5a1 1 0 01-1-1v-3M4 12h16"/>', clock: '<path d="M12 7v5l3 2M12 21a9 9 0 100-18 9 9 0 000 18z"/>'
  };
  function ic(n) { return '<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">' + IC[n] + '</svg>'; }
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  function safeUrl(u) { u = String(u || '').trim(); if (u && !/^https?:\/\//i.test(u)) u = 'https://' + u; return /^https?:\/\/[^\s"'<>]+$/i.test(u) ? u : ''; }

  // ---------- данные ----------
  function blank() { return { subs: [], del: {}, rates: Object.assign({}, DEF_RATES), ru: 0 }; }
  function normalize(s) {
    var b = blank(); s = s && typeof s === 'object' ? s : {};
    b.subs = (Array.isArray(s.subs) ? s.subs : []).filter(function (x) { return x && x.id && x.name; });
    b.del = s.del && typeof s.del === 'object' ? s.del : {};
    b.rates = Object.assign(b.rates, s.rates || {}); b.ru = Number(s.ru) || 0;
    return b;
  }
  var S;
  try { S = normalize(JSON.parse(localStorage.getItem(KEY) || 'null')); } catch (e) { S = blank(); }
  function save() {
    try { localStorage.setItem(KEY, JSON.stringify(S)); } catch (e) {}
    if (window.MMAccount && MMAccount.changed) MMAccount.changed();
  }
  function uid() { return Date.now().toString(36) + Math.random().toString(36).slice(2, 7); }
  function colorFor(name) { var h = 0; for (var i = 0; i < name.length; i++) h = (h * 31 + name.charCodeAt(i)) >>> 0; return PALETTE[h % PALETTE.length]; }
  function todayISO() { return D.iso(Date.now()); }
  function active() { return S.subs.filter(function (x) { return !x.cancelled; }); }
  function byId(id) { return S.subs.filter(function (x) { return x.id === id; })[0]; }
  function nextOf(x) { return D.nextFrom(x.anchor, x.period); }
  function toBase(p, cur) { return cur === 'KZT' ? p : p * (S.rates[cur] || 0); }
  function perMonth(x) { return toBase(x.price, x.currency) / (x.period === 'year' ? 12 : 1); }
  function perYear(x) { return toBase(x.price, x.currency) * (x.period === 'year' ? 1 : 12); }
  function fmt(n, cur) { var r = Math.round(n * 100) / 100, s = (r % 1 ? r.toFixed(2) : String(r)).replace(/\B(?=(\d{3})+(?!\d))/g, ' '); return s + ' ' + (SYM[cur || 'KZT'] || cur); }
  function dmy(iso) { var p = iso.split('-'); return Number(p[2]) + ' ' + MON[Number(p[1]) - 1]; }
  function dmyy(iso) { return dmy(iso) + ' ' + iso.slice(0, 4); }
  function daysTo(iso) { var a = iso.split('-').map(Number), t = new Date(); return Math.round((new Date(a[0], a[1] - 1, a[2]) - new Date(t.getFullYear(), t.getMonth(), t.getDate())) / 86400000); }
  function whenText(iso) { var n = daysTo(iso); return n === 0 ? 'сегодня' : n === 1 ? 'завтра' : n > 1 && n <= 7 ? 'через ' + n + ' дн.' : ''; }
  function service(x) { return CAT.filter(function (c) { return c.id === x.catalogId; })[0] || D.match(String(x.name || '')); }
  /* картинка: выбранная в приложении → из каталога → значок сайта; пока не загрузилась, видна буква */
  function picture(x) {
    var c = service(x), own = String(x.icon || '');
    if (/^https:\/\//i.test(own)) return safeUrl(own);
    if (c && c.icon) return c.icon;
    var link = safeUrl(x.cancel), domain = c ? c.domain : link.replace(/^https?:\/\/(www\.)?/i, '').split(/[\/?#]/)[0];
    return domain ? 'https://www.google.com/s2/favicons?sz=128&domain=' + encodeURIComponent(domain) : '';
  }
  function avatar(x, s) {
    var url = picture(x);
    return '<span class="av" aria-hidden="true" style="width:' + s + 'px;height:' + s + 'px;border-radius:' + Math.round(s * .33) + 'px;background:' + esc(x.color || colorFor(x.name)) + ';font-size:' + Math.round(s * .4) + 'px">' + esc(x.letter || x.name.charAt(0).toUpperCase()) +
      (url ? '<img src="' + esc(url) + '" alt="" loading="lazy" referrerpolicy="no-referrer">' : '') + '</span>';
  }
  /* ссылка отмены: своя, а если пусто — из каталога */
  function cancelUrl(x) { var c = service(x); return safeUrl(x.cancel) || safeUrl(c && c.cancel); }

  // ---------- состояние экрана ----------
  var V = { name: 'home' }, stack = [], root = document.getElementById('app'), toastTimer = 0;
  function go(name, extra, noPush) { if (!noPush) stack.push(V); V = Object.assign({ name: name }, extra || {}); render(); }
  function tab(name) { stack = []; V = { name: name }; render(); }
  function toast(t) { var el = document.createElement('div'); el.className = 'toast'; el.textContent = t; root.appendChild(el); setTimeout(function () { el.remove(); }, 2800); }
  function navBar() {
    var on = V.name === 'home' || V.name === 'detail' ? 'home' : V.name === 'cal' ? 'cal' : V.name === 'add' ? 'add' : '';
    return '<nav class="bar">' + [['home', 'home', 'Подписки'], ['cal', 'cal', 'Календарь'], ['add', 'add', 'Добавить']].map(function (b) {
      return '<button data-a="tab" data-v="' + b[0] + '" class="' + (on === b[0] ? 'on' : '') + '">' + ic(b[1]) + '<span>' + b[2] + '</span></button>';
    }).join('') + '</nav>';
  }

  // ---------- главная ----------
  function viewHome() {
    var list = active().sort(function (a, b) { return nextOf(a).localeCompare(nextOf(b)); }), m = 0, y = 0;
    list.forEach(function (x) { m += perMonth(x); y += perYear(x); });
    var seg = list.map(function (x) { return '<span style="flex:' + Math.max(perMonth(x), 1) + ';background:' + esc(x.color || colorFor(x.name)) + '"></span>'; }).join('');
    var now = new Date(), left = 0, mEnd = D.iso(new Date(now.getFullYear(), now.getMonth() + 1, 0).getTime());
    list.forEach(function (x) { var n = nextOf(x); if (n <= mEnd) left += toBase(x.price, x.currency); });
    var cancelled = S.subs.filter(function (x) { return x.cancelled; });
    var h = '<header class="top"><div><div class="sub">' + MON0[now.getMonth()] + ' ' + now.getFullYear() + '</div><h1>Подписки</h1></div><div style="display:flex;gap:8px">' +
      '<button class="ibtn" data-a="settings" aria-label="Настройки">' + ic('gear') + '</button><button class="ibtn" data-a="account" aria-label="Аккаунт">' + ic('user') + '</button></div></header><div class="scroll">';
    h += '<section class="hero"><div class="r"><span>Каждый месяц</span><span>' + list.length + ' ' + plural(list.length, 'подписка', 'подписки', 'подписок') + '</span></div><div class="big">' + fmt(m) + '</div>' +
      '<div class="seg">' + (seg || '<span style="flex:1;background:rgba(20,24,10,.25)"></span>') + '</div><div class="r" style="margin-top:12px"><span>За год ' + fmt(y) + '</span><span>До конца месяца ' + fmt(left) + '</span></div></section>';
    if (V.update) h += '<div class="note">Вышла новая версия ' + esc(V.update.version) + '. <a href="' + esc(V.update.url) + '">Скачать</a></div>';
    h += '<button class="cta" data-a="scan">' + ic('scan') + '<div><b>Найти подписки автоматически</b><span>По SMS и уведомлениям банка: название, цена и когда началась</span></div></button>';
    if (!list.length) h += '<div class="empty">Пока пусто. Нажмите «Найти подписки автоматически» или добавьте первую вручную.</div>';
    else {
      h += '<div class="h2"><h2>Скоро спишется</h2><span>по дате</span></div><div class="list">' + list.map(row).join('') + '</div>';
    }
    if (cancelled.length) h += '<div class="h2"><h2>Отменённые</h2><span>' + cancelled.length + '</span></div><div class="list">' + cancelled.map(function (x) {
      return '<button class="row" data-a="open" data-id="' + esc(x.id) + '" style="opacity:.6">' + avatar(x, 42) + '<span class="mid"><span class="nm">' + esc(x.name) + '</span><span class="dim">отменена ' + dmy(x.cancelled) + '</span></span><span class="pr">' + fmt(x.price, x.currency) + '</span></button>';
    }).join('') + '</div>';
    return h + '</div>';
  }
  function plural(n, a, b, c) { var m = n % 100, k = n % 10; return m > 10 && m < 20 ? c : k === 1 ? a : k > 1 && k < 5 ? b : c; }
  function row(x) {
    var n = nextOf(x), w = whenText(n);
    var sub = w ? '<span class="badge">' + w + '</span>' : '<span class="dim">' + dmy(n) + '</span>';
    return '<button class="row" data-a="open" data-id="' + esc(x.id) + '">' + avatar(x, 42) + '<span class="mid"><span class="nm">' + esc(x.name) + '</span>' + sub + '</span><span class="pr">' + fmt(x.price, x.currency) + (x.period === 'year' ? '<small>в год</small>' : '') + '</span></button>';
  }

  // ---------- карточка подписки ----------
  function viewDetail() {
    var x = byId(V.id); if (!x) return viewHome();
    var n = nextOf(x), url = cancelUrl(x), host = url ? url.replace(/^https?:\/\/(www\.)?/, '').split('/')[0] : '';
    var h = '<div class="back"><button class="ibtn" data-a="back" aria-label="Назад">' + ic('back') + '</button><span class="t">Подписка</span><span style="width:46px"></span></div><div class="scroll">';
    h += '<div class="center">' + avatar(x, 76) + '<h1>' + esc(x.name) + '</h1><div class="pill"><b>' + fmt(x.price, x.currency) + '</b> ' + (x.period === 'year' ? 'в год' : 'в месяц') + '</div></div>';
    h += '<div class="tiles">' + tile('cal', x.cancelled ? 'Отменена' : 'Следующее списание', x.cancelled ? dmyy(x.cancelled) : dmyy(n)) + tile('card', 'Оплата', esc(x.pay || 'Карта')) +
      tile('clock', 'Начало', x.start ? dmyy(x.start) : '—') + tile('check', 'За год', fmt(x.period === 'year' ? x.price : x.price * 12, x.currency)) + '</div>';
    if (x.priceChanged) h += '<div class="note">Цена менялась: раньше списывали ' + fmt(x.priceChanged, x.currency) + '.</div>';
    h += '<section class="panel"><h2>Как отменить</h2><ol class="steps"><li><i>1</i><span>' + (url ? 'Откройте страницу управления подпиской и войдите в аккаунт' : 'Откройте поиск и найдите официальную инструкцию сервиса') + '</span></li><li><i>2</i><span>Нажмите «Отменить подписку» и подтвердите</span></li><li><i>3</i><span>Вернитесь сюда и нажмите «Я уже отменил»</span></li></ol></section>';
    if (x.note) h += '<div class="note">' + esc(x.note) + '</div>';
    h += '<div class="acts">';
    if (!x.cancelled) {
      h += url ? '<a class="btn" href="' + esc(url) + '" target="_blank" rel="noopener">Отменить на ' + esc(host) + ' ' + ic('ext') + '</a>' :
        '<a class="btn" href="https://www.google.com/search?q=' + encodeURIComponent('как отменить подписку ' + x.name) + '" target="_blank" rel="noopener">Найти, как отменить ' + ic('ext') + '</a>';
      h += '<button class="btn o" data-a="cancelled" data-id="' + esc(x.id) + '">Я уже отменил</button>';
    } else h += '<button class="btn o" data-a="restore" data-id="' + esc(x.id) + '">Вернуть в список</button>';
    h += '<button class="btn o" data-a="edit" data-id="' + esc(x.id) + '">Изменить</button><button class="btn r" data-a="remove" data-id="' + esc(x.id) + '">Удалить из приложения</button></div></div>';
    return h;
  }
  function tile(i, k, v) { return '<div class="tile">' + ic(i) + '<span class="k">' + k + '</span><span class="v">' + v + '</span></div>'; }

  // ---------- календарь ----------
  function occurrences(x, y, m) {
    var a = x.anchor.split('-').map(Number), d = a[2], dim = new Date(y, m + 1, 0).getDate();
    if (x.period === 'year' && a[1] - 1 !== m) return null;
    var day = Math.min(d, dim), iso = y + '-' + String(m + 1).padStart(2, '0') + '-' + String(day).padStart(2, '0');
    if (x.start && iso < x.start) return null;
    return iso;
  }
  function viewCal() {
    var now = new Date(), y = V.y == null ? now.getFullYear() : V.y, m = V.m == null ? now.getMonth() : V.m;
    var items = [], map = {}, total = 0, today = todayISO();
    active().forEach(function (x) { var iso = occurrences(x, y, m); if (iso) { items.push({ x: x, iso: iso }); (map[iso] = map[iso] || []).push(x); if (iso >= today) total += toBase(x.price, x.currency); } });
    items.sort(function (a, b) { return a.iso.localeCompare(b.iso); });
    var first = (new Date(y, m, 1).getDay() + 6) % 7, dim = new Date(y, m + 1, 0).getDate(), cells = '';
    for (var i = 0; i < first; i++) cells += '<span></span>';
    for (var d = 1; d <= dim; d++) {
      var iso = y + '-' + String(m + 1).padStart(2, '0') + '-' + String(d).padStart(2, '0'), cls = iso === today ? 'today' : iso < today ? 'past' : '';
      cells += '<span class="d ' + cls + '"><span>' + d + '</span><span class="dots">' + (map[iso] || []).slice(0, 3).map(function (x) { return '<i style="background:' + (iso === today ? '#14180A' : esc(x.color || colorFor(x.name))) + '"></i>'; }).join('') + '</span></span>';
    }
    var h = '<header class="top"><div><div class="sub">Осталось списать в этом месяце</div><h1>' + fmt(total) + '</h1></div></header><div class="scroll"><div class="cal"><div class="hd"><button data-a="calmove" data-v="-1" aria-label="Предыдущий месяц">' + ic('back') + '</button><span>' + MON0[m] + ' ' + y + '</span><button data-a="calmove" data-v="1" aria-label="Следующий месяц">' + ic('next') + '</button></div><div class="grid">' +
      ['Пн', 'Вт', 'Ср', 'Чт', 'Пт', 'Сб', 'Вс'].map(function (w) { return '<span class="w">' + w + '</span>'; }).join('') + cells + '</div></div>';
    h += '<div class="h2"><h2>Списания в этом месяце</h2><span>' + items.length + '</span></div>';
    h += items.length ? '<div class="list">' + items.map(function (it) { return '<button class="row" data-a="open" data-id="' + esc(it.x.id) + '">' + avatar(it.x, 42) + '<span class="mid"><span class="nm">' + esc(it.x.name) + '</span><span class="dim">' + dmy(it.iso) + '</span></span><span class="pr">' + fmt(it.x.price, it.x.currency) + '</span></button>'; }).join('') + '</div>' : '<div class="empty">В этом месяце списаний нет.</div>';
    return h + '</div>';
  }

  // ---------- добавление и правка ----------
  function viewAdd() {
    var f = V.form = V.form || { cat: null, name: '', price: '', currency: 'KZT', period: 'month', anchor: '', start: '', pay: '', cancel: '' };
    var top = CAT.filter(function (c) { return c.popular; }).sort(function (a, b) { return a.popular - b.popular; });
    var h = '<header class="top"><div><div class="sub">' + (V.editId ? 'Изменить' : 'Вручную') + '</div><h1>' + (V.editId ? 'Подписка' : 'Новая подписка') + '</h1></div></header><div class="scroll">';
    if (!V.editId) {
      h += '<div class="chips">' + top.map(function (c) { return '<button class="chip' + (f.cat === c.id ? ' on' : '') + '" data-a="chip" data-id="' + c.id + '">' + avatar({ name: c.name, catalogId: c.id, color: c.color, letter: c.letter }, 38) + '<span>' + esc(c.name.split(' ')[0]) + '</span></button>'; }).join('') + '</div>';
    }
    h += field('name', 'Название', f.name, 'text', 'Например, Netflix') +
      '<div class="f2"><label class="f">Цена<input id="f-price" inputmode="decimal" value="' + esc(f.price) + '" placeholder="2 290"></label><label class="f">Валюта<select id="f-currency">' + Object.keys(SYM).map(function (c) { return '<option value="' + c + '"' + (c === f.currency ? ' selected' : '') + '>' + SYM[c] + ' ' + c + '</option>'; }).join('') + '</select></label></div>' +
      '<div class="f2"><label class="f">Период<select id="f-period"><option value="month"' + (f.period === 'month' ? ' selected' : '') + '>Каждый месяц</option><option value="year"' + (f.period === 'year' ? ' selected' : '') + '>Раз в год</option></select></label>' + field('anchor', 'Следующее списание', f.anchor, 'date') + '</div>' +
      '<div class="f2">' + field('start', 'Дата начала', f.start, 'date') + field('pay', 'Где оплачиваете', f.pay, 'text', 'Карта, напрямую') + '</div>' + field('cancel', 'Ссылка для отмены', f.cancel, 'url', 'https://…') +
      '<div class="note">Оплачиваете через Google Play или App Store? Отменять нужно там — укажите ссылку на страницу подписок.</div><div class="acts"><button class="btn" data-a="saveForm">Сохранить подписку</button></div></div>';
    return h;
  }
  function field(id, label, val, type, ph) { return '<label class="f">' + label + '<input id="f-' + id + '" type="' + type + '" value="' + esc(val) + '"' + (ph ? ' placeholder="' + esc(ph) + '"' : '') + '></label>'; }
  function readForm() {
    var f = V.form || {};
    ['name', 'price', 'currency', 'period', 'anchor', 'start', 'pay', 'cancel'].forEach(function (k) { var el = document.getElementById('f-' + k); if (el) f[k] = el.value; });
    V.form = f; return f;
  }
  function saveForm() {
    var f = readForm(), price = D.parseNum(String(f.price)), picked = CAT.filter(function (c) { return c.id === f.cat; })[0];
    var cat = picked && picked.name.toLowerCase() === f.name.trim().toLowerCase() ? picked : D.match(f.name);
    if (!f.name.trim()) return toast('Введите название');
    if (!price || price <= 0) return toast('Введите цену');
    if (!f.anchor) return toast('Укажите дату следующего списания');
    var x = V.editId ? byId(V.editId) : { id: uid(), source: 'manual' };
    if (!x) return tab('home');
    // если дату не меняли, сохраняем прежнюю точку отсчёта (31-е число не превращается в 28-е)
    var anchor = V.editId && x.anchor && f.anchor === V.shown && f.period === x.period ? x.anchor : f.anchor;
    var renamed = x.name && x.name !== f.name.trim(), link = safeUrl(f.cancel);
    var old = renamed ? CAT.filter(function (c) { return c.id === x.catalogId; })[0] : null;
    if (old && link === old.cancel) link = '';
    Object.assign(x, { name: f.name.trim(), price: price, currency: f.currency, period: f.period, anchor: anchor, start: f.start || x.start || '', pay: f.pay.trim(), cancel: link || safeUrl(cat && cat.cancel), u: Date.now() });
    if (cat) { x.catalogId = cat.id; x.color = cat.color; x.letter = cat.letter; x.note = cat.note || ''; }
    else if (renamed) { delete x.catalogId; delete x.letter; delete x.color; x.note = ''; }
    if (!x.color) x.color = colorFor(x.name);
    if (!V.editId) S.subs.push(x);
    delete S.del[x.id]; save(); toast('Сохранено'); stack = []; V = { name: 'detail', id: x.id }; render();
  }

  // ---------- автопоиск ----------
  function viewScan() {
    var sc = V.sc = V.sc || { found: null };
    var h = '<div class="back"><button class="ibtn" data-a="back" aria-label="Назад">' + ic('back') + '</button><span class="t">Автопоиск</span><span style="width:46px"></span></div><div class="scroll">';
    if (sc.found) {
      var sel = sc.found.filter(function (c) { return c.sel; }).length;
      h += '<div class="h2"><h2>Найдено: ' + sc.found.length + '</h2><span>' + (sc.msgCount ? 'прочитано ' + sc.msgCount + ' сообщений' : '') + '</span></div>';
      if (!sc.found.length) h += '<div class="empty">Подписок не нашлось. Подписки, оплаченные через Google Play или Apple, банк показывает общим названием — их можно добавить вручную.</div>';
      h += '<div class="list">' + sc.found.map(function (c, i) {
        var per = c.period === 'year' ? 'в год' : 'в месяц';
        return '<label class="chk"><input type="checkbox" data-a="pick" data-i="' + i + '"' + (c.sel ? ' checked' : '') + (c.exists ? ' disabled' : '') + '>' + avatar(c, 42) + '<span class="mid"><span class="nm" style="font-weight:700;font-size:15px">' + esc(c.name) + '</span><span class="dim">с ' + dmyy(c.start) + ' · ' + c.count + ' ' + plural(c.count, 'списание', 'списания', 'списаний') + '</span>' +
          '<span>' + (c.exists ? '<span class="badge m">уже в списке</span>' : c.cancelledAt ? '<span class="badge m">' + (c.lastCharge > c.cancelledAt ? 'списали после отмены!' : 'раньше отменяли') + '</span>' : c.confidence === 'high' ? '<span class="badge g">точно подписка</span>' : '<span class="badge m">похоже на подписку</span>') + '</span></span><span class="pr" style="font-family:Unbounded,sans-serif;font-size:13px;text-align:right">' + fmt(c.price, c.currency) + '<small style="display:block;color:var(--mute);font-family:Manrope,sans-serif;font-size:11px">' + per + '</small></span></label>';
      }).join('') + '</div><div class="acts"><button class="btn" data-a="scanAdd"' + (sel ? '' : ' disabled') + '>Добавить выбранные (' + sel + ')</button><button class="btn o" data-a="scanReset">Искать заново</button></div>';
      return h + '</div>';
    }
    h += '<div class="panel" style="margin-top:0"><h2>Как это работает</h2><div class="sec" style="margin:0">Приложение читает сообщения банка прямо на телефоне, находит повторяющиеся списания (Netflix, Spotify, YouTube и другие) и показывает название, цену и дату первого списания. Тексты сообщений никуда не отправляются — в облако попадает только список подписок.</div></div>';
    h += '<div class="acts">';
    if (native) {
      h += '<button class="btn" data-a="scanSms">' + ic('scan') + ' Прочитать SMS из банка</button>';
      h += '<button class="btn o" data-a="scanNotif">Уведомления банка: ' + (native.hasNotifAccess() ? 'включены, искать' : 'включить') + '</button>';
    }
    h += '</div><label class="f">' + (native ? 'Или вставьте текст SMS / выписки' : 'Вставьте текст SMS или выписки из банка') + '<textarea id="f-paste" placeholder="Покупка: 4 490,00 ₸. NETFLIX.COM. Доступно: …"></textarea></label><div class="acts"><button class="btn o" data-a="scanPaste">Найти в вставленном тексте</button></div>';
    if (sc.msg) h += '<div class="note">' + esc(sc.msg) + '</div>';
    return h + '</div>';
  }
  function finish(msgs, label) {
    var found = D.find(msgs, { base: 'KZT' });
    found.forEach(function (c) {
      var same = S.subs.filter(function (x) { return (c.catalogId && x.catalogId === c.catalogId) || x.name.toLowerCase() === c.name.toLowerCase(); });
      c.exists = same.some(function (x) { return !x.cancelled; });
      c.cancelledAt = same.map(function (x) { return x.cancelled || ''; }).sort().pop() || '';
      c.sel = !c.exists && !c.cancelledAt && (c.confidence === 'high' || !!c.catalogId);
    });
    V.sc = { found: found, msgCount: msgs.length, label: label }; render();
  }
  function scanAdd() {
    var n = 0;
    (V.sc.found || []).forEach(function (c) {
      if (!c.sel || c.exists) return;
      S.subs.push({ id: uid(), name: c.name, letter: c.letter || c.name.charAt(0).toUpperCase(), color: c.color || colorFor(c.name), catalogId: c.catalogId, price: c.price, currency: c.currency, period: c.period,
        anchor: c.lastCharge, start: c.start, pay: 'Карта', cancel: c.cancel || '', note: c.note || '', priceChanged: c.priceChanged, source: 'auto', u: Date.now() });
      n++;
    });
    save(); toast('Добавлено: ' + n); tab('home');
  }

  // ---------- настройки ----------
  function viewSettings() {
    var used = {}; S.subs.forEach(function (x) { if (x.currency !== 'KZT') used[x.currency] = 1; });
    var cur = Object.keys(used); if (!cur.length) cur = ['USD', 'EUR', 'RUB'];
    var h = '<div class="back"><button class="ibtn" data-a="back" aria-label="Назад">' + ic('back') + '</button><span class="t">Настройки</span><span style="width:46px"></span></div><div class="scroll">';
    h += '<div class="panel" style="margin-top:0"><h2>Курсы для итога</h2><div class="sec" style="margin:0 0 6px">Подписки в другой валюте пересчитываются в тенге. Курсы примерные — поменяйте на свои.</div>' + cur.map(function (c) { return '<label class="f">1 ' + c + ' = … ₸<input id="rate-' + c + '" inputmode="decimal" value="' + esc(S.rates[c] || '') + '"></label>'; }).join('') + '<div class="acts"><button class="btn o" data-a="saveRates">Сохранить курсы</button></div></div>';
    h += '<div class="panel"><h2>Аккаунт</h2><div class="sec" style="margin:0 0 10px">Один аккаунт для всех сайтов Drakkkkon. После входа подписки сами переходят между телефоном и компьютером.</div><button class="btn" data-a="account">Аккаунт и синхронизация</button></div>';
    if (native) h += '<div class="panel"><h2>Доступ к данным</h2><div class="sec" style="margin:0 0 10px">SMS: ' + (native.hasSms() ? 'разрешено' : 'не разрешено') + '. Уведомления банка: ' + (native.hasNotifAccess() ? 'включены' : 'выключены') + '.</div><button class="btn o" data-a="notifSettings">Открыть доступ к уведомлениям</button></div>';
    h += '<div class="sec" style="text-align:center">Мое_подписки ' + VERSION + '</div>';
    return h + '</div>';
  }

  // ---------- вывод ----------
  function render() {
    var body = V.name === 'home' ? viewHome() : V.name === 'detail' ? viewDetail() : V.name === 'cal' ? viewCal() : V.name === 'add' ? viewAdd() : V.name === 'scan' ? viewScan() : V.name === 'settings' ? viewSettings() : viewHome();
    var keep = root.querySelector('.scroll'), st = keep ? keep.scrollTop : 0;
    var nonav = V.name === 'detail' || V.name === 'scan' || V.name === 'settings';
    root.innerHTML = body + (nonav ? '' : navBar());
    root.classList.toggle('nonav', nonav);
    var sc = root.querySelector('.scroll'); if (sc && V._same) sc.scrollTop = st; V._same = false;
  }
  function back() { if (!stack.length) return false; V = stack.pop(); render(); return true; }

  var A = {
    tab: function (el) { tab(el.dataset.v); },
    open: function (el) { go('detail', { id: el.dataset.id }); },
    back: function () { if (!back()) tab('home'); },
    scan: function () { go('scan'); },
    settings: function () { go('settings'); },
    account: function () { if (window.MMAccount) MMAccount.open(); else toast('Аккаунт не загрузился — проверьте интернет'); },
    chip: function (el) {
      var f = readForm(), c = CAT.filter(function (x) { return x.id === el.dataset.id; })[0];
      if (!c) return; f.cat = c.id; f.name = c.name; f.cancel = c.cancel || ''; V._same = true; render();
    },
    saveForm: saveForm,
    edit: function (el) { var x = byId(el.dataset.id); go('add', { editId: x.id, shown: nextOf(x), form: { cat: x.catalogId || null, name: x.name, price: String(x.price), currency: x.currency, period: x.period, anchor: nextOf(x), start: x.start || '', pay: x.pay || '', cancel: x.cancel || '' } }); },
    cancelled: function (el) { var x = byId(el.dataset.id); x.cancelled = todayISO(); x.u = Date.now(); save(); toast('Отмечено как отменённая'); V._same = true; render(); },
    restore: function (el) { var x = byId(el.dataset.id); delete x.cancelled; x.u = Date.now(); save(); render(); },
    remove: function (el) {
      if (!confirm('Удалить «' + byId(el.dataset.id).name + '» из приложения? Это не отменяет саму подписку.')) return;
      var id = el.dataset.id; S.subs = S.subs.filter(function (x) { return x.id !== id; }); S.del[id] = Date.now(); save(); tab('home');
    },
    calmove: function (el) {
      var now = new Date(), y = V.y == null ? now.getFullYear() : V.y, m = (V.m == null ? now.getMonth() : V.m) + Number(el.dataset.v);
      if (m < 0) { m = 11; y--; } if (m > 11) { m = 0; y++; } V.y = y; V.m = m; render();
    },
    scanSms: function () {
      if (!native) return;
      if (!native.hasSms()) { native.requestSms(); return; }
      try { var msgs = JSON.parse(native.readSms(400)); if (native.hasNotifAccess()) msgs = msgs.concat(JSON.parse(native.readNotifs())); finish(msgs, 'sms'); } catch (e) { V.sc = { msg: 'Не удалось прочитать SMS: ' + e.message }; render(); }
    },
    scanNotif: function () {
      if (!native) return;
      if (!native.hasNotifAccess()) { native.openNotifSettings(); V.sc = { msg: 'Включите «Мое_подписки» в списке и вернитесь. Бот увидит только новые уведомления, которые придут после включения.' }; render(); return; }
      try { finish(JSON.parse(native.readNotifs()), 'notif'); } catch (e) { V.sc = { msg: 'Не удалось прочитать уведомления: ' + e.message }; render(); }
    },
    notifSettings: function () { if (native) native.openNotifSettings(); },
    scanPaste: function () {
      var t = (document.getElementById('f-paste') || {}).value || '';
      if (t.trim().length < 10) return toast('Вставьте текст сообщений');
      // каждое сообщение — на своей строке; дата в строке (01.12.2026 / 2026-12-01) или сегодняшняя
      var msgs = t.split(/\n+/).map(function (line) {
        var m = line.match(/(\d{1,2})[./](\d{1,2})[./](\d{2,4})/), iso = line.match(/(\d{4})-(\d{2})-(\d{2})/), d = Date.now();
        if (iso) d = new Date(+iso[1], +iso[2] - 1, +iso[3], 12).getTime();
        else if (m) { var yy = +m[3]; if (yy < 100) yy += 2000; d = new Date(yy, +m[2] - 1, +m[1], 12).getTime(); }
        return { t: line, d: d };
      }).filter(function (x) { return x.t.trim(); });
      finish(msgs, 'paste');
    },
    pick: function (el) { V.sc.found[+el.dataset.i].sel = el.checked; V._same = true; render(); },
    scanAdd: scanAdd,
    scanReset: function () { V.sc = null; render(); },
    saveRates: function () {
      document.querySelectorAll('[id^="rate-"]').forEach(function (el) { var v = D.parseNum(el.value.replace(',', '.')); if (v > 0) S.rates[el.id.slice(5)] = v; });
      S.ru = Date.now(); save(); toast('Курсы сохранены');
    }
  };
  // картинка не загрузилась или это пустой значок 16×16 — остаётся буква
  function dropBad(e) { var el = e.target; if (el.tagName === 'IMG' && el.parentNode.classList.contains('av') && (e.type === 'error' || el.naturalWidth < 32)) el.remove(); }
  document.addEventListener('error', dropBad, true);
  document.addEventListener('load', dropBad, true);
  document.addEventListener('click', function (e) {
    var el = e.target.closest('[data-a]'); if (!el || el.tagName === 'INPUT' && el.type === 'checkbox') return;
    if (A[el.dataset.a]) { e.preventDefault(); A[el.dataset.a](el); }
  });
  document.addEventListener('change', function (e) { var el = e.target; if (el.dataset && el.dataset.a === 'pick') A.pick(el); });

  // сообщения от приложения Android
  window.Subs = {
    version: VERSION,
    back: back,
    onNative: function (type, payload) {
      if (type === 'sms-perm') {
        if (payload === 'granted') A.scanSms(); else { V.sc = { msg: 'Без доступа к SMS автопоиск не работает. Можно вставить текст сообщений вручную или разрешить доступ в настройках телефона.' }; render(); }
      }
    }
  };

  // синхронизация с аккаунтом: снимок целиком, у каждой подписки своё время правки
  var snapshot = {
    get: function () { return JSON.parse(JSON.stringify(S)); },
    key: function (s) { return JSON.stringify(s); },
    merge: function (l, r) {
      l = normalize(l); r = normalize(r);
      var del = Object.assign({}, l.del); Object.keys(r.del).forEach(function (k) { del[k] = Math.max(del[k] || 0, r.del[k]); });
      var map = {};
      l.subs.concat(r.subs).forEach(function (x) { var c = map[x.id]; if (!c || (x.u || 0) > (c.u || 0)) map[x.id] = x; });
      var subs = Object.keys(map).filter(function (id) { return (del[id] || 0) <= (map[id].u || 0); }).sort().map(function (id) { return map[id]; });
      var newer = r.ru > l.ru ? r : l;
      return { subs: subs, del: del, rates: newer.rates, ru: newer.ru };
    },
    apply: function (m) { S = normalize(m); try { localStorage.setItem(KEY, JSON.stringify(S)); } catch (e) {} V._same = true; render(); return Promise.resolve(); }
  };
  if (window.MMAccount) MMAccount.setup({ app: 'podpiski', title: 'Мое_подписки', snapshot: snapshot, note: 'Тот же аккаунт, что на ваших других сайтах. Подписки хранятся на устройстве всегда, а после входа — ещё и в облаке.' });

  // проверка новой версии (только в приложении)
  if (native) {
    fetch(UPDATE_URL + '?t=' + Date.now()).then(function (r) { return r.json(); }).then(function (j) {
      var a = String(j.version).split('.').map(Number), b = VERSION.split('.').map(Number);
      for (var i = 0; i < 3; i++) { if ((a[i] || 0) > b[i]) { V.update = j; if (V.name === 'home') render(); break; } if ((a[i] || 0) < b[i]) break; }
    }).catch(function () {});
  }
  render();
})();
