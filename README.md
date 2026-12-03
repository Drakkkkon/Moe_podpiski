# Мое_подписки 1.1.0

Учёт ежемесячных подписок: сколько уходит в месяц и за год, когда следующее списание, календарь списаний и ссылка, где отменить.

- **Приложение Android** — нативное (без веб-оболочки): свои экраны и анимации, работает без интернета.
- **Автопоиск.** Читает SMS и уведомления банка на телефоне и находит подписки: название, цену и дату первого списания. Тексты сообщений никуда не отправляются.
- **Картинки.** Значки сервисов из App Store, Google и DuckDuckGo, поиск по названию или своя картинка из галереи (хранится только на телефоне).
- **Отмена.** Для Netflix, Spotify, YouTube Premium, iCloud+, Google Play, Яндекс Плюс, ChatGPT, Microsoft 365, Adobe и Disney+ ссылка подставляется сама.
- **Аккаунт.** Общий аккаунт Firebase для всех сайтов Drakkkkon (проект money99774).
- **Сайт:** https://drakkkkon.github.io/Moe_podpiski/ (без доступа к SMS; можно вставить текст сообщений вручную).
- **Версии и APK:** https://drakkkkon.github.io/maymani/index.html (карточка «Мое_подписки»).

## Файлы
`index.html`, `style.css`, `app.js` — сайт; `catalog.js` — известные сервисы, значки и ссылки отмены (общий для сайта и приложения); `detect.js` — поиск подписок в тексте сообщений; `mm-account.js` — общий вход.
`android/src/…/core` — движок (даты, суммы, поиск подписок, слияние данных); `data` — хранение, аккаунт, картинки; `ui` — экраны и анимации.

## Проверка
`node tools/test-detect.js` — поиск на тестовых сообщениях.
`sh tools/androidtest/run-tests.sh` — тесты приложения (Robolectric, без телефона). Нужны JDK, Gradle 8, Android SDK (`tools/androidtest/local.properties` со строкой `sdk.dir=…`).
`cd tools/androidtest && gradle lintDebug` — анализ кода.

## Сборка APK
`SDK_BT=…/build-tools/35.0.0 SDK_JAR=…/platforms/android-35/android.jar KEYSTORE=…/key.jks KEYPASS=… sh android/build.sh Podpiski_v1.1.0.apk`
Ключ подписи хранится отдельно и на GitHub не выкладывается. С другим ключом новую версию нельзя поставить поверх старой.
