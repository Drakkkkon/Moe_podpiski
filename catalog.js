/* Каталог известных сервисов: как их узнать в SMS и куда идти, чтобы отменить подписку.
   cancel — страница управления подпиской; если её нет (null), приложение даёт кнопку «Найти, как отменить». */
(function (root) {
  'use strict';
  var C = [
    { id: 'netflix', name: 'Netflix', letter: 'N', color: '#C0283A', aliases: ['netflix'], cancel: 'https://www.netflix.com/cancelplan' },
    { id: 'spotify', name: 'Spotify', letter: 'S', color: '#1DA45A', aliases: ['spotify'], cancel: 'https://www.spotify.com/account/subscription/' },
    { id: 'youtube', name: 'YouTube Premium', letter: 'Y', color: '#E0452B', aliases: ['youtubepremium', 'youtube premium', 'youtube music', 'youtubemusic', 'google*youtube', 'google *youtube', 'youtube'], cancel: 'https://www.youtube.com/paid_memberships' },
    { id: 'googleone', name: 'Google One', letter: 'G', color: '#3B78E7', aliases: ['google one', 'googleone', 'google storage', 'google *one'], cancel: 'https://one.google.com/settings' },
    { id: 'googleplay', name: 'Google Play', letter: 'G', color: '#3B78E7', aliases: ['google play', 'googleplay', 'google *play', 'google*play'], cancel: 'https://play.google.com/store/account/subscriptions', note: 'Это подписки, купленные через Google Play. Откроется список — выберите нужную.' },
    { id: 'icloud', name: 'iCloud+', letter: 'i', color: '#5A7BB0', aliases: ['icloud', 'apple.com/bill', 'apple.com bill', 'itunes', 'apple services'], cancel: 'https://apps.apple.com/account/subscriptions' },
    { id: 'applemusic', name: 'Apple Music', letter: 'A', color: '#D6405A', aliases: ['apple music', 'applemusic'], cancel: 'https://apps.apple.com/account/subscriptions' },
    { id: 'telegram', name: 'Telegram Premium', letter: 'T', color: '#2B7FBF', aliases: ['telegram premium', 'telegram', 'tg premium'], cancel: 'https://play.google.com/store/account/subscriptions', note: 'Если Premium куплен в приложении Telegram через Google Play — отменяется в Google Play. Через @PremiumBot — в самом Telegram: Настройки → Telegram Premium.' },
    { id: 'yandexplus', name: 'Яндекс Плюс', letter: 'Я', color: '#7A4FD0', aliases: ['яндекс плюс', 'яндекс.плюс', 'yandex plus', 'yandex.plus', 'yandexplus', 'плюс мульти', 'yandex*plus'], cancel: 'https://plus.yandex.ru/' },
    { id: 'kinopoisk', name: 'Кинопоиск', letter: 'К', color: '#E8742A', aliases: ['кинопоиск', 'kinopoisk'], cancel: null },
    { id: 'okko', name: 'Okko', letter: 'O', color: '#8A4FE0', aliases: ['okko', 'окко'], cancel: null },
    { id: 'ivi', name: 'ivi', letter: 'i', color: '#E0453A', aliases: ['ivi.ru', 'ivi'], cancel: null },
    { id: 'megogo', name: 'Megogo', letter: 'M', color: '#E04A6B', aliases: ['megogo', 'мегого'], cancel: null },
    { id: 'wink', name: 'Wink', letter: 'W', color: '#E0603A', aliases: ['wink.ru', 'wink'], cancel: null },
    { id: 'chatgpt', name: 'ChatGPT Plus', letter: 'C', color: '#10A37F', aliases: ['openai', 'chatgpt'], cancel: 'https://chatgpt.com/', note: 'Откройте профиль → «Мой тариф» → «Управление подпиской».' },
    { id: 'claude', name: 'Claude', letter: 'C', color: '#D97757', aliases: ['anthropic', 'claude.ai', 'claude ai'], cancel: 'https://claude.ai/settings/billing' },
    { id: 'ms365', name: 'Microsoft 365', letter: 'M', color: '#D9531E', aliases: ['microsoft 365', 'microsoft*365', 'office 365', 'microsoft*store', 'msbill', 'microsoft'], cancel: 'https://account.microsoft.com/services' },
    { id: 'gamepass', name: 'Xbox Game Pass', letter: 'X', color: '#2E9E3E', aliases: ['game pass', 'gamepass', 'xbox'], cancel: 'https://account.microsoft.com/services' },
    { id: 'psplus', name: 'PlayStation Plus', letter: 'P', color: '#2F6FD0', aliases: ['playstation', 'ps plus', 'sony interactive'], cancel: null },
    { id: 'adobe', name: 'Adobe', letter: 'A', color: '#E0302A', aliases: ['adobe'], cancel: 'https://account.adobe.com/plans' },
    { id: 'canva', name: 'Canva', letter: 'C', color: '#00A6B8', aliases: ['canva'], cancel: 'https://www.canva.com/settings/billing-and-teams' },
    { id: 'dropbox', name: 'Dropbox', letter: 'D', color: '#2F6FE0', aliases: ['dropbox'], cancel: 'https://www.dropbox.com/account/plan' },
    { id: 'notion', name: 'Notion', letter: 'N', color: '#6B756F', aliases: ['notion labs', 'notion.so', 'notion'], cancel: null },
    { id: 'disney', name: 'Disney+', letter: 'D', color: '#2B4FA0', aliases: ['disney plus', 'disney+', 'disneyplus'], cancel: 'https://www.disneyplus.com/account/subscription' },
    { id: 'max', name: 'Max (HBO)', letter: 'M', color: '#5A3AD0', aliases: ['hbo max', 'hbomax', 'max.com'], cancel: null },
    { id: 'prime', name: 'Amazon Prime', letter: 'A', color: '#1F8FD0', aliases: ['amazon prime', 'prime video', 'amzn prime'], cancel: 'https://www.amazon.com/mc' },
    { id: 'duolingo', name: 'Duolingo', letter: 'D', color: '#58A700', aliases: ['duolingo'], cancel: null },
    { id: 'crunchyroll', name: 'Crunchyroll', letter: 'C', color: '#F47521', aliases: ['crunchyroll'], cancel: null },
    { id: 'beeline', name: 'Билайн (услуга)', letter: 'Б', color: '#E0B000', aliases: ['beeline', 'билайн'], cancel: null },
    { id: 'tele2', name: 'Tele2 / Altel', letter: 'T', color: '#3A4A5A', aliases: ['tele2', 'altel', 'теле2', 'алтел'], cancel: null },
    { id: 'kcell', name: 'Kcell / Activ', letter: 'K', color: '#2FA8E0', aliases: ['kcell', 'activ', 'кселл'], cancel: null }
  ];
  root.PD_CATALOG = C;
  if (typeof module !== 'undefined') module.exports = C;
})(typeof window !== 'undefined' ? window : globalThis);
