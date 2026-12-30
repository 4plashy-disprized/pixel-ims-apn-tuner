# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [**Українська**](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Налаштування постійних операторських точок доступу APN та активація VoLTE, VoWiFi, VoNR і 5G NSA/SA на Google Pixel 6–11 та сумісних пристроях Android 12–17+ (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS та LineageOS). Права Root, комп'ютер і сторонні утиліти (Shizuku) не потрібні.**

📦 Завантажити: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Знімки екрана

<p align="center">
  <img src="./screenshots/uk.png" alt="Pixel IMS &amp; APN Tuner — IMS: зареєстровано (VoWiFi)" width="320">
</p>

---

### Призначення застосунку

Смартфони Google Pixel активують VoLTE, VoWiFi та 5G за замовчуванням лише для операторів з офіційного переліку сертифікації Google. Під час використання SIM-картки несертифікованого оператора (наприклад, Київстар, Vodafone, lifecell або операторів інших країн) виникають такі обмеження:

- **Під час голосового виклику припиняється передача мобільних даних**, а пристрій перемикається у мережу **3G або 2G** (чи виклик завершується з помилкою в регіонах без покриття 3G).
- **У системних налаштуваннях SIM-картки відсутні перемикачі VoLTE, викликів через Wi-Fi (VoWiFi) та 5G.**
- **Реєстрація VoLTE блокується на 30 хвилин після короткого переходу в 3G** (наприклад, у ліфті, метро чи підземному паркінгу) через помилку `invalid P-CSCF`. За відсутності виділених профілів `ims`, `xcap` і `mms` не працюють MMS, переадресація викликів та VoWiFi.
- **Сервери деяких операторів відхиляють заголовок SIP `User-Agent`** несертифікованих пристроїв Google Pixel, попри повну сумісність модемів Pixel 6–10 (Samsung Shannon) і Pixel 11 (MediaTek M90 / AOSP `ImsStack`) зі стандартами 3GPP IMS.

**Pixel IMS & APN Tuner** усуває ці обмеження в одному автономному застосунку (~800 КБ):
- **Вбудована база операторів (`1 902` профілі: `964` MNO + `938` MVNO; на Pixel — `877` несертифікованих профілів із визначенням за `SPN`, `GID1` та `IMSI`):** Сформована на основі прошивки **Samsung Galaxy S26** та оновлень GSMA TS.32 (`ts32profileupdate.json`). Записує постійні профілі **Internet, IMS, MMS і XCAP APN** із бітовими масками радіомереж, що виключають блокування в 3G.
- **Повний набір параметрів сигналізації IMS:** Налаштовує адреси й порти серверів `XCAP` та `BSF` (GBA), резервування `ISIM`/`USIM`, URI тристоронніх конференцій VoLTE, SMS і USSD через IMS, захист утримання виклику `RTP`/`RTCP`, параметри `SIP`/`IPsec`/`GRUU`/екстрених викликів `5G NR`/`single-SA ePDG` (для Pixel 11) та таймери SIP `reg_expires`.
- **Активація функцій IMS і 5G:** Вмикає VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE та резервні виклики Cross-SIM. За потреби встановлює **IMS User-Agent від Samsung S26** (включно з індивідуальними шаблонами для `75` MNO та `57` MVNO).
- **Збереження цілісності системи:** Працює локально без Root-доступу, розблокування завантажувача, ПК та Shizuku. Google Wallet, банківські застосунки та системні оновлення OTA працюють у штатному режимі.

---

### Швидкий старт

#### Процедура 1. Первинне налаштування (одноразове сполучення)

1. Підключіть пристрій до мережі Wi-Fi (домашньої, офісної або точки доступу іншого смартфона).
   > **Примітка:** Активне підключення до Wi-Fi потрібне лише для запуску «Налагодження через Wi-Fi». Після застосування налаштувань VoLTE і 5G працюють через мобільну мережу без Wi-Fi.
2. Відкрийте **Налаштування → Про телефон** і натисніть **7 разів на «Номер збірки»** для увімкнення розділу **Для розробників**.
3. Відкрийте **Налаштування → Система → Для розробників → Налагодження через Wi-Fi** та увімкніть перемикач.
4. Позначте **«Завжди дозволяти в цій мережі»** у системному запиті та натисніть **Дозволити**.
   > **Примітка для OEM-прошивок:** На **Xiaomi MIUI / HyperOS** додатково увімкніть **«Налагодження через USB (Налаштування безпеки)»** у розділі «Для розробників». На **ColorOS / OxygenOS / Realme UI** увімкніть **«Вимкнути моніторинг дозволів»**.
5. Відкрийте **Pixel IMS & APN Tuner** і надайте запитувані дозволи (Телефон, Сповіщення, а на Android 17+ — Пристрої поблизу / Локальна мережа).
6. Натисніть **«Почати сполучення»** у картці **«Локальний канал ADB»**. Застосунок виведе сповіщення та відкриє меню **Налагодження через Wi-Fi**.
7. Натисніть **«Підключити пристрій за допомогою коду підключення»**. Не закривайте діалогове вікно з 6-значним кодом.
8. Відкрийте панель сповіщень, натисніть **«Ввести код»** у сповіщенні застосунку, введіть 6 цифр і натисніть кнопку надсилання.
9. Поверніться у застосунок і переконайтеся, що в картці **«Локальний канал ADB»** відображається стан **«Підключено — готово до застосування»**.

#### Процедура 2. Стандартна робота

1. Перевірте картку SIM-картки. Рекомендовані для вашого оператора функції вибрано автоматично.
2. Натисніть **«Застосувати»** (або **«Застосувати до всіх SIM»** за використання двох SIM-карток).
3. Зачекайте 3–5 секунд і переконайтеся, що відображаються рядки **«IMS: зареєстровано»** та **«Активні функції: VoLTE, …»**.
4. У разі увімкнення **VoWiFi** натисніть **«Налаштування SIM»** → **«Виклики через Wi-Fi»**, увімкніть перемикач та оберіть режим викликів.

---

### Довідник індикаторів, параметрів і кнопок

#### Індикатори стану в картці SIM-картки

- **`Профіль бази: <Оператор> (<MCCMNC>) · <Режим> / <Прапорці>`** — SIM-картку розпізнано у вбудованій базі з 1 902 профілів (`964` MNO + `938` MVNO; на Pixel — `877`). Позначення прапорців:
  - `LTE_WIFI`: Підтримка VoLTE та VoWiFi.
  - `LTE_ONLY`: Підтримка лише VoLTE.
  - `EVS`: Підтримка аудіокодека 3GPP EVS (HD+ Voice).
  - `USSI`: Підтримка USSD-команд через IMS.
  - `ePDG`: Наявність профілю `Iwlan` / `ePDG` IKEv2 від Samsung S26.
  - `MVNO`: Збіг правила віртуального оператора за `SPN`, `GID1` або `IMSI`.
- **`Сертифікований оператор Google (заводський профіль)`** — Оператор має офіційний профіль Google `CarrierSettings` на Pixel. Функції, активні в заводському профілі, захищено позначкою `(системний профіль)`. Підміну User-Agent Samsung S26 та запис APN вимкнено. Відсутні функції (`5G NSA/SA`, `VoNR`, `ViLTE`, `LTE+`) застосовуються точковою дельтою без зміни штатних параметрів ePDG, XCAP, кодеків та MTU.
- **`Стандартний профіль GSMA #4 / #6 (заводський інтернет-APN збережено)`** — Оператор відсутній у базі та не сертифікований Google. Застосовується еталонна конфігурація **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) Profile #4 (VoLTE) / Profile #6 (VoWiFi)** ([довідка Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, резерв `ISIM`/`USIM`, 18-годинний `Iwlan` rekey і таймери NAT-T/DPD). Існуючі інтернет- і MMS-профілі APN зберігаються без змін, а в картці доступний перемикач **«Стандартний APN 3GPP „ims“»**.
- **`IMS: зареєстровано (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: не зареєстровано`** — Відображає стан реєстрації на сервері IMS оператора та активну радіотехнологію в реальному часі.
- **`Активні функції: ...`** — Відображає чинні системні прапорці напряму зі служби `CarrierConfigLoader` (наприклад, `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Неактивні прапорці з позначкою `(системний профіль)`** — Позначають функції, які вже увімкнено в заводському профілі Google, запобігаючи їх випадковому вимкненню.

#### Основні параметри SIM-картки

| Параметр | Призначення |
| :--- | :--- |
| **VoLTE (виклики 4G)** | Вмикає голосові виклики HD Voice у мережі 4G LTE без перемикання у 3G/2G і зберігає мобільні дані під час розмови. Рекомендовано для всіх мереж LTE. |
| **VoWiFi (виклики через Wi-Fi та значок)** | Забезпечує виклики та SMS через мережу Wi-Fi за слабкого або відсутнього стільникового сигналу. За замовчуванням встановлює пріоритет **«Виклики через Wi-Fi»** зі збереженням ручного вибору в налаштуваннях SIM. Застосовує операторські параметри **`Iwlan` / `ePDG` IKEv2** (`214` профілів з `epdg_apns_conf.xml` Samsung S26: виділені FQDN/IP шлюзів ePDG, `DEVICE_IDENTITY` IMEI, групи DH `MODP 3072/4096`, Child SA PFS і таймери IKE/ESP rekey) для несертифікованих Google мереж. |
| **VoNR (виклики 5G)** | Виконує голосові виклики безпосередньо в мережі 5G NR без переходу в 4G LTE. |
| **5G NSA/SA та шкала сигналу NR** | Активує режими **5G NSA та 5G SA** (`[1, 2]`), відкриває бітові маски NR (`USER` / `CARRIER`) і режим `EN-DC`, забороняє стеку IMS вимикати 5G SA за відсутності VoNR (`ims.sa_disable_policy_int = 0`) та вирівнює пороги індикатора сигналу **5G NR (`SS-RSRP`)** зі стандартною шкалою 4G LTE (`[-128, -118, -108, -98]` дБм). |
| **Точки доступу APN оператора (Internet, IMS, MMS, XCAP · 1902)** | Записує перевірені профілі APN від Samsung S26 (`Internet`, `MMS`, `IMS` із масками 4G/5G/IWLAN та `XCAP`), включно із синхронізованим L3 **`MTU` (`mtu`, `mtu_v4`, `mtu_v6`)** на Android 13–17. **Зберігається постійно після перезавантаження.** |
| **Стандартний APN 3GPP «ims» (IPv4v6, 4G/5G/Wi-Fi)** | Відображається лише для невідомих операторів на профілі GSMA. Створює стандартну точку доступу `ims` без зміни існуючих профілів Internet і MMS. |

#### Додаткові параметри (`Додатково ▸`)

| Параметр | Призначення |
| :--- | :--- |
| **IMS User-Agent від Samsung S26** | Встановлює заголовок SIP `User-Agent` сертифікованого **Samsung Galaxy S26** (`75` шаблонів MNO, `57` шаблонів MVNO та базовий профіль S26). Усуває відмову в реєстрації IMS у операторів із перевіркою моделі пристрою. Вмикається автоматично лише за наявності індивідуального `User-Agent` оператора в базі. |
| **Аудіокодек EVS (HD+ Voice)** | Налаштовує операторський профіль **3GPP EVS (`nb-swb` до 32 кГц, `5.9–24.4 кбіт/с`)** із `imsprofile.json` та `ts32profileupdate.json` Samsung S26 на **Pixel 6–10 (`ShannonImsService`)** і **Pixel 11 (`com.android.imsstack` / MediaTek M90)** з резервним переходом на `AMR-WB` / `AMR-NB`. Задає поріг **SIP `UDP → TCP` MTU (`mss_size`, не більше `1200` байт у VoWiFi)**, захист утримання виклику **`RTP`/`RTCP`**, транспорт **`SIP` / `IPsec` / шифри / `GRUU`** (Pixel 11) і таймери **SIP (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Вмикається автоматично для `417` профілів із підтримкою EVS (`302` MNO + `115` MVNO). |
| **ViLTE (відеовиклики 4G/5G)** | Вмикає підтримку операторських відеовикликів у штатному застосунку «Телефон». Налаштовує орієнтацію відео 3GPP CVO (`urn:3gpp:video-orientation`) і періодичні ключові кадри H.264 на Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi у роумінгу** | Дозволяє роботу викликів через Wi-Fi у міжнародному роумінгу та відкриває вибір режиму роумінгу в налаштуваннях SIM. |
| **Керування викликами через IMS (UT / XCAP)** | Забезпечує налаштування переадресації, очікування та заборони викликів через 4G, 5G і Wi-Fi (`XCAP`) без переходу у 2G/3G (з адресами й портами серверів `XCAP` / `BSF`, URI конференцій VoLTE та SMS поверх IMS). |
| **Команди USSD через IMS (резерв 3G)** | Надсилає запити USSD через 4G, 5G і VoWiFi (`USSD_OVER_IMS_PREFERRED`) з автоматичним переходом на 3G/2G у разі недоступності IMS. |
| **Резервні виклики через другу SIM (Cross-SIM)** | На пристроях із двома SIM-картками маршрутизує виклики та SMS першої SIM-картки (за відсутності сигналу) через мобільні дані другої SIM-картки. |
| **Агрегація частот і значок LTE+ / 4G+** | Вимикає прихований поріг ширини смуги Pixel для відображення значка `LTE+` / `4G+` за активної агрегації частот та вмикає вузол `LTE_CA_ENABLEMENT` (`12300`) у Samsung Shannon RIL на Tensor (Pixel 6–10). |
| **Піктограма 4G / 4G+ (замість LTE)** | Замінює `LTE` на `4G` / `4G+` у рядку стану (`show_4g_for_lte_data_icon_bool = true`). |
| **Значок 5G+ (NR Advanced у Sub-6)** | Налаштовує AOSP `NetworkTypeController` (`5g_icon_configuration_string`, глобальні смуги Sub-6 `NgranBands`, поріг смуги NR `>= 40 МГц`, підтримку 5G SA, обхід `PCO` та утримання у `RRC_IDLE`) для відображення `5G+` у Sub-6 TDD (`n41`/`n77`/`n78`/`n79`) та за агрегації 5G NR-CA. |
| **Режим викликів через Wi-Fi** | Напряму задає пріоритет `ImsMmTelManager` (**За замовчуванням**, **Пріоритет Wi-Fi**, **Пріоритет мобільної мережі** або **Тільки Wi-Fi**). |
| **Відображуване ім'я оператора** | Задає власну назву мережі (`carrier_name_string`) у рядку стану та на екрані блокування (зручно для MVNO й тревел-eSIM). |
| **Розблокувати ручне редагування APN** | Відкриває створення й редагування точок доступу APN у системних налаштуваннях SIM. |

#### Кнопки дій та картка «Параметри»

- **«Застосувати»** — Записує вибрану конфігурацію для цієї SIM-картки та запускає перереєстрацію IMS.
- **«Скинути»** — Видаляє всі перевизначення для SIM-картки, відновлює заводські APN і системний профіль за замовчуванням.
- **«Налаштування SIM»** — Відкриває системний екран налаштувань вибраної SIM-картки.
- **«Застосувати до всіх SIM»** *(за двох активних SIM)* — Послідовно застосовує налаштування до всіх активних SIM-карток.
- **«Застосовувати автоматично після запуску»** *(у картці **«Параметри»**)* — Рекомендовано на Android 16 QPR2+ та Android 17+. Точки доступу **APN** (та базовий **VoLTE на Pixel 6–10**) зберігаються у `telephony.db` постійно, а сесійні параметри `CarrierConfig` (**VoLTE на Pixel 11+**, **VoWiFi**, **5G / VoNR**, **IMS User-Agent від Samsung S26**, **Cross-SIM**) очищуються під час вимкнення. За увімкненого параметра застосунок відновлює конфігурацію через Wi-Fi після запуску, системного оновлення OTA, оновлення застосунку, заміни SIM / eSIM або зовнішнього скидання `CarrierConfig` (наприклад, після виходу з меню `*#*#4636#*#*`). Налагодження через Wi-Fi запускається автоматично, а в разі встановлення іншої SIM-картки перевизначення слота очищується.
- **«Вимикати Налагодження через Wi-Fi під час простою»** *(у картці **«Параметри»**, за замовчуванням вимкнено)* — Встановлює `adb_wifi_enabled = 0` під час виходу із застосунку, після 60 секунд бездіяльності та одразу після фонового застосування. Знижує витрату заряду батареї та приховує системне сповіщення. Потребує дозволу **«Завжди дозволяти в цій мережі»**. На Android 12–17 під час натискання **«Застосувати»** налагодження запускається автоматично (стан **«Очікування — Налагодження через Wi-Fi зупинено (вмикається під час застосування)»**). На Android 18+ система забороняє автоматичний запуск (`MANAGE_DEBUGGING`). Застосунок, як і раніше, вимикає налагодження через оболонку ADB під час виходу та після фонового застосування. Вмикайте Налагодження через Wi-Fi вручну перед наступним застосуванням або після перезавантаження.
- **«Перевірка інтернету (Captive Portal)»** *(розгортувана картка)* — Задає глобальні сервери перевірки з'єднання `captive_portal_http_url` і `captive_portal_https_url` (`generate_204`) у `Settings.Global` із глобальними пресетами (**Google**, **Cloudflare**, **GrapheneOS**), пресетами КНР / OEM (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), перевіркою середньої затримки **«Тест (204)»** у мс за серією запитів та визначенням оверлеїв `NetworkStack`. Зберігається після перезавантаження.
- **«Мова»** *(кнопка вгорі праворуч)* — Перемикає мову інтерфейсу застосунку між 15 локалізаціями.
- **«Діагностика»** *(кнопка в картці **«Журнал»**)* — Формує локальний звіт з автоматичною перевіркою проблем (конфліктні IMS-утиліти, вимкнені системні пакети, звірка перемикачів із фактичним `CarrierConfig`, стан `siminfo` / MMTel, ланцюжок допуску 5G NR / EN-DC та активні смуги, активні PDN-сесії, список APN і події IMS/IWLAN/радіомодуля) для перегляду, копіювання, надсилання `.txt` або відкриття форми GitHub Issues у браузері (відповідно до GDPR: без автоматичного надсилання; номери телефонів, IMSI, ICCID, IMEI/EID, особисті домени, IP та ID стільників приховуються локально).
- **«Перевірити оновлення»** *(кнопка внизу екрана)* — Запитує останній реліз на GitHub через HTTPS виключно за натисканням (без фонового мережевого трафіку) та відкриває сторінку завантаження за наявності нової версії.

---

### Усунення несправностей (FAQ)

<details>
<summary><b>1. Після натискання «Застосувати» залишається стан «IMS: не зареєстровано». Що перевірити?</b></summary>

1. Переконайтеся, що **послугу VoLTE/VoWiFi активовано на вашому номері у оператора** (через застосунок оператора або службу підтримки).
2. Перевірте, що пристрій зареєстровано в мережі **4G (LTE) або 5G**.
3. Якщо оператор не підтримує VoWiFi, зніміть прапорець **«VoWiFi (виклики через Wi-Fi та значок)»** і натисніть **«Застосувати»**.
4. Увімкніть **Режим польоту** на 5–10 секунд і вимкніть його.
</details>

<details>
<summary><b>2. Чи зберігаються налаштування після перезавантаження телефону без Wi-Fi?</b></summary>

- **Усі точки доступу APN (`Internet`, `IMS`, `MMS`, `XCAP`) та базовий VoLTE на Pixel 6–10 (`ShannonImsService`) зберігаються після перезавантаження** без Wi-Fi (`telephony.db`).
- **На Android 12–15 та Android 16 (до QPR2):** Усі параметри зберігаються постійно (`[persistent]`).
- **На Android 16 QPR2+ та Android 17+:** Сесійні параметри `CarrierConfig` (**VoLTE на Pixel 11+ (`com.android.imsstack`)**, **VoWiFi**, **5G / VoNR**, **Samsung S26 User-Agent**, **Cross-SIM**, **ViLTE**, **значки LTE+ / 5G+**) очищуються під час вимкнення. Залиште застосунок встановленим з увімкненою опцією **«Застосовувати автоматично після запуску»** для відновлення через довірену мережу Wi-Fi.
</details>

<details>
<summary><b>3. У картці «Локальний канал ADB» зазначено «Не підключено» після ранішого сполучення. Чи потрібно сполучати заново?</b></summary>

**Ні.** Ключ сполучення вже збережено в пам'яті пристрою. Підключіться до довіреної мережі Wi-Fi та натисніть **«Перевірити»** — застосунок автоматично увімкне Налагодження через Wi-Fi, якщо система вимкнула його після перезавантаження.
</details>

<details>
<summary><b>4. Стан «IMS: зареєстровано», VoLTE працює, але виклики через Wi-Fi (VoWiFi) не активні.</b></summary>

1. Натисніть **«Налаштування SIM»** → **«Виклики через Wi-Fi»**.
2. Увімкніть перемикач і оберіть пріоритет **«Виклики через Wi-Fi»**.
3. Для перевірки увімкніть **Режим польоту**, увімкніть **Wi-Fi** і здійсніть тестовий виклик.
</details>

<details>
<summary><b>5. Чи впливає застосунок на Google Wallet, банківські застосунки та оновлення OTA?</b></summary>

**Ні.** Застосунок не використовує Root, не розблоковує завантажувач, не змінює розділ `/system` і не виконує фонових зовнішніх з'єднань (ADB працює локально через `127.0.0.1`, а зовнішні запити надсилаються лише під час натискання **«Тест (204)»** або **«Перевірити оновлення»**). Google Wallet, банки та оновлення OTA працюють без обмежень.
</details>

<details>
<summary><b>6. Як відновити заводські налаштування за замовчуванням?</b></summary>

Натисніть **«Скинути»** у картці SIM за стану каналу ADB **«Підключено»** (або **«Очікування»**), або видаліть застосунок, перезавантажте пристрій і скиньте APN за замовчуванням у налаштуваннях SIM.
</details>

---

### Технічна архітектура: запобігання 30-хвилинному блокуванню після переходу в 3G

1. **Причина блокування VoLTE після короткого переходу в 3G:**
   - У заводській базі Pixel (`others.pb`) для несертифікованих операторів відсутня точка `type="ims"`, а під час ручного створення APN приховані бітові маски залишаються рівними `0` (усі мережі, включно з 2G та 3G).
   - Під час короткого переходу в **3G** (ліфт, метро, паркінг) Android запитує `IMS PDN` у 3G, отримує порожній `P-CSCF = []`, і служба `ShannonImsService` вмикає блокування **`BLOCK_PDN_BY_INVALID_PCSCF = 1` на 30 хвилин активного часу CPU (30–90 хвилин)**.
2. **Виключення 2G/3G через бітові маски (`ApnProvisioner`):**
   Застосунок записує у `content://telephony/carriers` профіль `ims` із синхронними масками `network_type_bitmask`, `lingering_network_type_bitmask` та `bearer_bitmask`, що **виключають 2G і 3G**:
   - **`LTE_WIFI`** (VoLTE + VoWiFi): `network_type_bitmask = 659456` (`LTE 4096 | IWLAN 131072 | NR 524288`), `bearer_bitmask = 663552`;
   - **`LTE_ONLY`** (лише VoLTE без шлюзу VoWiFi `ePDG`): `network_type_bitmask = 528384` (`LTE 4096 | NR 524288`), `bearer_bitmask = 532480`;
   - **`WIFI_ONLY`**: `network_type_bitmask = 131072` (`IWLAN`).
   Під час переходу в 3G Android штатно завершує сесію `ims` без помилки `invalid P-CSCF` і за 1–2 секунди відновлює VoLTE після повернення в 4G/5G.
3. **Захист під час зміни мережі `4G → 3G` в операторів із `wildcard-APN` (`ShannonImsService`):** якщо під час запиту LTE-сесії `ims` сигнал переходить із 4G у 3G, 3G-шлюз із `wildcard-APN` може повернути `P-CSCF = []`. Ця порожня відповідь встигає надійти до `ShannonImsService` до завершення 3G-сесії (`RAT_NOT_ALLOWED`). Для несертифікованих у Google SIM на Pixel 6–10 (`ImsStack.SHANNON`) клас `Config` встановлює `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. Він також задає `vendor.ims.carrier_timer_timeout_for_blocking_pdn_by_invalid_pcscf_msec_int` рівним значенню `reg_retry_base_time` із Samsung S26 (`30 000 мс` за замовчуванням замість `1 800 000 мс`).

---

### Збірка з вихідного коду

```sh
./build.sh    # створює pixel-ims-apn-tuner.apk
```

#### Оновлення бази операторів (`generate-carrier-db.py`)

Файл `res/raw/carrier_db.json` уже включено до репозиторію. Для повторної генерації бази за допомогою [`generate-carrier-db.py`](./generate-carrier-db.py) (стандартний Python 3 без сторонніх пакетів):

<details>
<summary><b>Необхідні вхідні файли та способи їх отримання</b></summary>

1. **Файли Google Pixel** (`./firmware/pixel/CarrierSettings/`): `carrier_list.pb`, `others.pb` та всі `*.pb`.
   - **Зі смартфона Pixel через ADB (без Root):** `adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`
   - **Або з офіційного образу прошивки Pixel** ([developers.google.com/android/images](https://developers.google.com/android/images) → розпакувати `product.img` → `etc/CarrierSettings/`).
2. **Файли Samsung One UI на модемі Shannon** (`./firmware/samsung/`): `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json`, `apns-conf.xml` та (необов'язково) `ts32profileupdate.json`, `epdg_apns_conf.xml` і `build.prop`.
   - **Зі смартфона Samsung Exynos/Shannon (S24/S25/S26 серії `B`, без Root):**
     ```sh
     mkdir -p firmware/samsung
     adb pull /system/etc/apns-conf.xml firmware/samsung/
     adb pull /system/etc/epdg_apns_conf.xml firmware/samsung/
     adb pull /system/build.prop firmware/samsung/
     adb pull /system/priv-app/imsservice/imsservice.apk /tmp/imsservice.apk
     unzip -j /tmp/imsservice.apk "res/raw/mnomap.json" "res/raw/imsswitch.json" "res/raw/imsprofile.json" "res/raw/globalsettings.json" -d firmware/samsung/
     ```
   - **Або з офіційної прошивки Samsung** (`SM-S942B` `EUX` через `Bifrost` / `samloader` → `AP_*.tar.md5` → `super.img.lz4` → `system.img`).
3. **Запуск:** `./generate-carrier-db.py --update && ./build.sh` *(каталог `./firmware/` додано до `.gitignore` — файли прошивок зберігайте лише локально).*
</details>

---

### Подяки та використані напрацювання

**Власна розробка проєкту:** Концепція автоматичного запису постійних **операторських профілів APN для IMS** (`Internet`, `IMS` із захистом від блокування `invalid P-CSCF` у 3G, `MMS`, `XCAP`) та побудова бази `CARRIER_DB` шляхом зіставлення бази Google Pixel із прошивкою Samsung Galaxy S26 (на тому ж сімействі модемів Shannon) є авторською розробкою цього проєкту.

У частині локального каналу ADB та перевизначень `CarrierConfig` проєкт спирається на рішення відкритих проєктів:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Автономна архітектура локальної петлі Налагодження через Wi-Fi + `UiAutomation` та збірка скриптом `build.sh` без Gradle.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Перевизначення `CarrierConfig` на Pixel, підміна `ims.ims_user_agent_string`, безпечні прапорці `UiAutomation` для служб доступності та підтримка Dual-SIM.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — Привілейована `Instrumentation` (`--no-restart`), ключі обходу перевірок MMTEL/Entitlement на Android 14–17 та автовидача дозволів.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Автоматичний запуск Налагодження через Wi-Fi (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), автозастосування під час запуску за наявності Wi-Fi (`JobScheduler`), ізольований режим на Android 12–13 та читання прапорців із `ICarrierConfigLoader`.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — Прапорець `--no-hidden-api-checks`, перемикач ViLTE, швидкий перехід у налаштування SIM та пакетне застосування до всіх SIM.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** та **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Вбудований клієнт ADB over TLS / SPAKE2 та доступ до прихованих API Android.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) та **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Специфікація еталонних профілів **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) та огляд універсального механізму VoLTE.

---

## Ліцензія

[MIT](./LICENSE) — базовано на [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
