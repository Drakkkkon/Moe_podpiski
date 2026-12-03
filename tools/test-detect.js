global.PD_CATALOG = require('../catalog.js');
const D = require('../detect.js');
const T = (y,m,d)=>new Date(y,m-1,d,12).getTime();
const M = [];
// Netflix: 5 списаний в тенге, цена выросла
[[2026,7,8,3990],[2026,8,8,3990],[2026,9,8,4490],[2026,10,8,4490],[2026,11,8,4490]].forEach(([y,m,d,a])=>M.push({t:`Покупка: ${String(a).replace(/(\d)(\d{3})$/,'$1 $2')},00 ₸. NETFLIX.COM. Доступно: 150 000,00 ₸`,d:T(y,m,d)}));
// Spotify, формат Halyk (латиница)
[[2026,9,11],[2026,10,11],[2026,11,11]].forEach(([y,m,d])=>M.push({t:`Oplata 2290.00 KZT SPOTIFY P3A12 Dostupno: 98 000.00 KZT`,d:T(y,m,d)}));
// YouTube — через Google, доллар + тенге в одном SMS
M.push({t:'Purchase 11.99 USD (5 990 KZT) GOOGLE *YouTubePremium. Balance 40 000 KZT',d:T(2026,11,19)});
// Единственное списание Telegram
M.push({t:'Списание 2 190 ₸ Telegram Premium. Остаток 12 345 ₸',d:T(2026,11,5)});
// Неизвестный сервис, 3 раза, одинаково (спортзал)
[[2026,9,28],[2026,10,28],[2026,11,28]].forEach(([y,m,d])=>M.push({t:`Оплата 12000 ₸ FITNESS PLANET ALMATY. Остаток 5 000 ₸`,d:T(y,m,d)}));
// Шум: разовые покупки, пополнение, возврат, баланс
M.push({t:'Покупка: 8 500 ₸. MAGNUM CASH&CARRY. Остаток: 90 000 ₸',d:T(2026,11,2)});
M.push({t:'Покупка: 7 200 ₸. MAGNUM CASH&CARRY. Остаток: 80 000 ₸',d:T(2026,11,9)});
M.push({t:'Пополнение 50 000 ₸ на карту. Остаток 130 000 ₸',d:T(2026,11,10)});
M.push({t:'Возврат 4 490 ₸ NETFLIX.COM',d:T(2026,11,12)});
M.push({t:'Ваш баланс 150 000 ₸',d:T(2026,11,13)});
// Дубль уведомления (SMS + push в тот же день)
M.push({t:'Покупка: 4 490,00 ₸. NETFLIX.COM. Доступно: 150 000,00 ₸',d:T(2026,11,8)+3600000});
const r = D.find(M,{today:T(2026,12,3)});
console.log(JSON.stringify(r.map(x=>({n:x.name,p:x.price,c:x.currency,per:x.period,start:x.start,next:x.next,cnt:x.count,conf:x.confidence,was:x.priceChanged})),null,1));
const byName=n=>r.find(x=>x.name===n);
const assert=(c,m)=>{if(!c){console.error('FAIL',m);process.exitCode=1}else console.log('ok  ',m)};
assert(r.length===5,'найдено ровно 5 (Netflix, Spotify, YouTube, Telegram, спортзал), а не '+r.length);
assert(byName('Netflix')&&byName('Netflix').count===5&&byName('Netflix').price===4490&&byName('Netflix').start==='2026-07-08'&&byName('Netflix').next==='2026-12-08','Netflix: 5 списаний, цена 4490, начало 08.07, следующее 08.12, дубль и возврат не считаются');
assert(byName('Netflix').priceChanged===3990,'Netflix: заметил, что раньше было 3990');
assert(byName('Spotify')&&byName('Spotify').price===2290&&byName('Spotify').confidence==='high','Spotify: латиница, высокая уверенность');
assert(byName('YouTube Premium')&&byName('YouTube Premium').price===5990&&byName('YouTube Premium').currency==='KZT','YouTube: взял сумму в тенге, а не в долларах');
assert(byName('Telegram Premium')&&byName('Telegram Premium').confidence==='medium'&&byName('Telegram Premium').next==='2026-12-05','Telegram: одно списание — средняя уверенность, следующее 05.12');
const gym=r.find(x=>!x.catalogId);
assert(gym&&gym.price===12000&&gym.count===3,'Неизвестный сервис найден по повторам: '+(gym&&gym.name));
assert(!r.some(x=>/magnum/i.test(x.name)),'разовые покупки в магазине не попали');
assert(D.nextFrom('2026-01-31','month',T(2026,2,10))==='2026-02-28','31 января → 28 февраля');
assert(D.parseNum('4 490,00')===4490&&D.parseNum('1,234.50')===1234.5&&D.parseNum('1.234,50')===1234.5&&D.parseNum('2290.00')===2290,'разбор чисел');
assert(D.match('NETFLIX.COM').id==='netflix'&&D.match('APPLE.COM/BILL').id==='apple','каталог: Netflix и Apple');
assert(!D.match('climax.com')&&!D.match('Activation fee'),'короткие названия не находятся внутри слов');
assert(D.find([{t:'Отклонено: недостаточно средств 4 490 ₸ NETFLIX.COM',d:T(2026,11,13)}]).length===0,'отклонённый платёж не считается');
