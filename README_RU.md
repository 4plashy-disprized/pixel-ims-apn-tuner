# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [**Русский**](./README_RU.md)

**Настройка постоянных операторских точек доступа APN и активация VoLTE, VoWiFi, VoNR и 5G NSA/SA на Google Pixel 6–11 и совместимых устройствах Android 12–17+ (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS и LineageOS). Права Root, компьютер и сторонние приложения (Shizuku) не требуются.**

📦 Скачать: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Скриншоты

<p align="center">
  <img src="./screenshots/ru.png" alt="Pixel IMS &amp; APN Tuner — IMS: зарегистрирован (VoWiFi)" width="320">
</p>

---

### Назначение приложения

Смартфоны Google Pixel активируют VoLTE, VoWiFi и 5G по умолчанию только для операторов из официального перечня сертификации Google. При установке SIM-карты несертифицированного оператора (например, в Беларуси, России, Украине, Казахстане, странах СНГ, Восточной Европы, Азии или Латинской Америки) возникают следующие ограничения:

- **Во время голосового вызова прерывается передача мобильных данных**, а устройство переключается в сеть **3G или 2G** (либо вызов завершается с ошибкой в регионах без покрытия 3G).
- **В системных настройках SIM-карты отсутствуют переключатели VoLTE, вызовов по Wi-Fi (VoWiFi) и 5G.**
- **Регистрация VoLTE блокируется на 30 минут после кратковременного перехода в 3G** (например, в лифте, метро или подземном паркинге) из-за ошибки `invalid P-CSCF`. При отсутствии выделенных профилей `ims`, `xcap` и `mms` не работают MMS, переадресация вызовов и VoWiFi.
- **Серверы ряда операторов отклоняют заголовок SIP `User-Agent`** несертифицированных устройств Google Pixel, несмотря на полную совместимость модемов Pixel 6–10 (Samsung Shannon) и Pixel 11 (MediaTek M90 / AOSP `ImsStack`) со стандартами 3GPP IMS.

**Pixel IMS & APN Tuner** устраняет эти ограничения в одном автономном приложении (~800 КБ):
- **Встроенная база операторов (`1 822` профиля: `949` MNO + `873` MVNO; на Pixel — `848` несертифицированных профилей с определением по `SPN`, `GID1` и `IMSI`):** Сформирована на основе прошивки **Samsung Galaxy S26** и обновлений GSMA TS.32 (`ts32profileupdate.json`). Записывает постоянные профили **Internet, IMS, MMS и XCAP APN** с битовыми масками радиосетей, исключающими блокировку в 3G.
- **Полный набор параметров сигнализации IMS:** Настраивает адреса и порты серверов `XCAP` и `BSF` (GBA), резервирование `ISIM`/`USIM`, URI трёхсторонних конференций VoLTE, SMS и USSD через IMS, защиту удержания вызова `RTP`/`RTCP`, параметры `SIP`/`IPsec`/`GRUU`/экстренных вызовов `5G NR`/`single-SA ePDG` (для Pixel 11) и таймеры SIP `reg_expires`.
- **Активация функций IMS и 5G:** Включает VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE и резервные вызовы Cross-SIM. При необходимости устанавливает **IMS User-Agent от Samsung S26** (включая индивидуальные шаблоны для `75` MNO и `57` MVNO).
- **Сохранение целостности системы:** Работает локально без Root-доступа, разблокировки загрузчика, ПК и Shizuku. Google Wallet, банковские приложения и системные обновления OTA работают в штатном режиме.

---

### Быстрый старт

#### Процедура 1. Первичная настройка (однократное сопряжение)

1. Подключите устройство к сети Wi-Fi (домашней, офисной или точке доступа другого смартфона).
   > **Примечание:** Активное подключение к Wi-Fi требуется только для запуска «Отладки по Wi-Fi». После применения настроек VoLTE и 5G работают через мобильную сеть без Wi-Fi.
2. Откройте **Настройки → О телефоне** и нажмите **7 раз на «Номер сборки»** для включения раздела **Для разработчиков**.
3. Откройте **Настройки → Система → Для разработчиков → Отладка по Wi-Fi** и включите переключатель.
4. Отметьте **«Всегда разрешать в этой сети»** в системном запросе и нажмите **Разрешить**.
   > **Примечание для OEM-прошивок:** На **Xiaomi MIUI / HyperOS** дополнительно включите **«Отладка по USB (Настройки безопасности)»** в разделе «Для разработчиков». На **ColorOS / OxygenOS / Realme UI** включите **«Отключить мониторинг разрешений»**.
5. Откройте **Pixel IMS & APN Tuner** и предоставьте запрашиваемые разрешения (Телефон, Уведомления, а на Android 17+ — Устройства поблизости / Локальная сеть).
6. Нажмите **«Начать сопряжение»** в карточке **«Локальный канал ADB»**. Приложение выведет уведомление и откроет меню **Отладка по Wi-Fi**.
7. Нажмите **«Подключить устройство с помощью кода подключения»**. Не закрывайте диалоговое окно с 6-значным кодом.
8. Откройте панель уведомлений, нажмите **«Ввести код»** в уведомлении приложения, введите 6 цифр и нажмите кнопку отправки.
9. Вернитесь в приложение и убедитесь, что в карточке **«Локальный канал ADB»** отображается статус **«Подключено — готово к применению»**.

#### Процедура 2. Стандартная работа

1. Проверьте карточку SIM-карты. Рекомендуемые для вашего оператора функции выбраны автоматически.
2. Нажмите **«Применить»** (или **«Применить ко всем SIM»** при использовании двух SIM-карт).
3. Подождите 3–5 секунд и убедитесь, что отображаются строки **«IMS: зарегистрирован»** и **«Активные функции: VoLTE, …»**.
4. При включении **VoWiFi** нажмите **«Настройки SIM»** → **«Вызовы по Wi-Fi»**, включите переключатель и выберите предпочтительный режим вызовов.

---

### Справочник индикаторов, параметров и кнопок

#### Индикаторы состояния в карточке SIM-карты

- **`Профиль базы: <Оператор> (<MCCMNC>) · <Режим> / <Флаги>`** — SIM-карта распознана во встроенной базе из 1 822 профилей (`949` MNO + `873` MVNO; на Pixel — `848`). Обозначения флагов:
  - `LTE_WIFI`: Поддержка VoLTE и VoWiFi.
  - `LTE_ONLY`: Поддержка только VoLTE.
  - `EVS`: Поддержка аудиокодека 3GPP EVS (HD+ Voice).
  - `USSI`: Поддержка USSD-команд через IMS.
  - `ePDG`: Наличие профиля `Iwlan` / `ePDG` IKEv2 от Samsung S26.
  - `MVNO`: Совпадение правила виртуального оператора по `SPN`, `GID1` или `IMSI`.
- **`Сертифицированный оператор Google (заводской профиль)`** — Оператор имеет официальный профиль Google `CarrierSettings` на Pixel. Функции, активные в заводском профиле, защищены пометкой `(системный профиль)`. Подмена User-Agent Samsung S26 и запись APN отключены. Недостающие функции (например, `5G NSA/SA`, `VoNR`, `ViLTE` или `LTE+`) применяются точечной дельтой без изменения штатных параметров ePDG, XCAP, кодеков и MTU.
- **`Стандартный профиль GSMA #4 / #6 (заводской интернет-APN сохранён)`** — Оператор отсутствует в базе и не сертифицирован Google. Применяется эталонная конфигурация **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) Profile #4 (VoLTE) / Profile #6 (VoWiFi)** ([справка Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, резерв `ISIM`/`USIM`, 18-часовой `Iwlan` rekey и таймеры NAT-T/DPD). Существующие интернет- и MMS-профили APN сохраняются без изменений, а в карточке становится доступен переключатель **«Стандартный APN 3GPP „ims“»**.
- **`IMS: зарегистрирован (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: не зарегистрирован`** — Отображает состояние регистрации на сервере IMS оператора и активную радиотехнологию в реальном времени (`RegistrationCallback`).
- **`Активные функции: ...`** — Отображает действующие системные флаги напрямую из службы `CarrierConfigLoader` (например, `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Неактивные флажки с пометкой `(системный профиль)`** — Указывают на функции, уже включённые в заводском профиле Google, предотвращая их случайное отключение.

#### Основные параметры SIM-карты

| Параметр | Назначение и применение |
| :--- | :--- |
| **VoLTE (вызовы 4G)** | Включает голосовые вызовы HD Voice в сети 4G LTE без переключения в 3G/2G и сохраняет передачу мобильных данных во время разговора. Рекомендуется для всех сетей LTE. |
| **VoWiFi (вызовы по Wi-Fi и значок)** | Обеспечивает голосовые вызовы и SMS через сеть Wi-Fi при слабом или отсутствующем сотовом сигнале. По умолчанию устанавливает приоритет **«Вызовы по Wi-Fi»** с сохранением ручного выбора в настройках SIM. Применяет операторские параметры **`Iwlan` / `ePDG` IKEv2** (`214` профилей из `epdg_apns_conf.xml` Samsung S26: выделенные FQDN/IP шлюзов ePDG, передача `DEVICE_IDENTITY` IMEI, группы DH `MODP 3072/4096`, Child SA PFS и таймеры IKE/ESP rekey) для несертифицированных в Google сетей. |
| **VoNR (вызовы 5G)** | Выполняет голосовые вызовы непосредственно в сети 5G NR без перехода в 4G LTE. |
| **5G NSA/SA и шкала сигнала NR** | Активирует режимы **5G NSA и 5G SA** (`carrier_nr_availabilities_int_array = [1, 2]`), открывает битовые маски NR (`USER` / `CARRIER`) и режим `EN-DC`, а также предотвращает отключение 5G SA стеком IMS при неактивном VoNR (`ims.sa_disable_policy_int = 0`). Выравнивает пороги индикатора сигнала **5G NR (`SS-RSRP`)** со стандартной шкалой 4G LTE (`[-128, -118, -108, -98]` дБм вместо заводских `[-110, -90, -80, -65]` дБм). Не изменяет прошивку модема `cfg.db`. |
| **Точки доступа APN оператора (Internet, IMS, MMS, XCAP · 1822)** | Записывает проверенные профили APN от Samsung S26 (`Internet`, `MMS`, `IMS` с масками 4G/5G/IWLAN и `XCAP`), включая синхронизированный L3 **`MTU` (`mtu`, `mtu_v4`, `mtu_v6`)** для сетей IPv4/IPv6 на Android 13–17. **Сохраняется постоянно после перезагрузки.** |
| **Стандартный APN 3GPP «ims» (IPv4v6, 4G/5G/Wi-Fi)** | Отображается только для неизвестных операторов на профиле GSMA. Создаёт стандартную точку доступа `ims` без изменения существующих профилей Internet и MMS. |

#### Дополнительные параметры (`Дополнительно ▸`)

| Параметр | Назначение |
| :--- | :--- |
| **IMS User-Agent от Samsung S26** | Устанавливает заголовок SIP `User-Agent` сертифицированного **Samsung Galaxy S26** (`75` шаблонов MNO, `57` шаблонов MVNO и базовый профиль S26). Устраняет отказ в регистрации IMS у операторов с проверкой модели устройства. Включается по умолчанию только при наличии индивидуального `User-Agent` оператора в базе. |
| **Аудиокодек EVS (HD+ Voice)** | Настраивает операторский профиль **3GPP EVS (`nb-swb` до 32 кГц, `5.9–24.4 кбит/с`)** из `imsprofile.json` и `ts32profileupdate.json` Samsung S26 на **Pixel 6–10 (`ShannonImsService`)** и **Pixel 11 (`com.android.imsstack` / MediaTek M90)** с резервным переходом на `AMR-WB` / `AMR-NB`. Задаёт порог **SIP `UDP → TCP` MTU (`mss_size`, не более `1200` байт для VoWiFi)**, защиту удержания вызова **`RTP`/`RTCP`**, транспорт **`SIP` / `IPsec` / шифры / `GRUU`** (Pixel 11) и таймеры **SIP (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Включается автоматически для `417` профилей с поддержкой EVS (`302` MNO + `115` MVNO). |
| **ViLTE (видеовызовы 4G/5G)** | Включает поддержку операторских видеовызовов в штатном приложении «Телефон» при поддержке со стороны сети. Настраивает ориентацию видео 3GPP CVO (`urn:3gpp:video-orientation`) и периодические ключевые кадры H.264 на Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi в роуминге** | Разрешает работу вызовов по Wi-Fi в международном роуминге и открывает выбор режима роуминга в настройках SIM. |
| **Управление вызовами через IMS (UT / XCAP)** | Обеспечивает настройку переадресации, ожидания и запрета вызовов через 4G, 5G и Wi-Fi (`XCAP`) без перехода в 2G/3G. Применяет адреса и порты серверов `XCAP` / `BSF` (`81`, `8080`, `443` TLS), URI конференц-связи VoLTE и SMS поверх IMS. |
| **Команды USSD через IMS (резерв 3G)** | Устанавливает режим `USSD_OVER_IMS_PREFERRED (1)`: отправляет запросы USSD (`*100#` и др.) через 4G, 5G и VoWiFi (`3GPP USSI`) с автоматическим переходом на 3G/2G CS при недоступности IMS или ответе `SIP 380`. |
| **Резервные вызовы через вторую SIM (Cross-SIM)** | На устройствах с двумя SIM-картами маршрутизирует вызовы и SMS первой SIM-карты (при отсутствии сигнала сети) через мобильные данные второй SIM-карты. |
| **Агрегация частот и значок LTE+ / 4G+** | Отключает скрытый порог ширины полосы Pixel для отображения значка `LTE+` / `4G+` при активной агрегации несущих. На устройствах Tensor (Pixel 6–10) проверяет и включает узел `LTE_CA_ENABLEMENT` (`12300`) в Samsung Shannon RIL. |
| **Разблокировать ручное редактирование APN** | Открывает создание и редактирование точек доступа APN в системных настройках SIM при наличии блокировки в профиле оператора. |

#### Кнопки действий и карточка «Параметры»

- **«Применить»** — Записывает выбранную конфигурацию для данной SIM-карты и запускает перерегистрацию IMS.
- **«Сбросить»** — Удаляет все переопределения для данной SIM-карты, восстанавливает заводские точки доступа APN и системный профиль по умолчанию.
- **«Настройки SIM»** — Открывает системный экран настроек выбранной SIM-карты.
- **«Применить ко всем SIM»** *(отображается при двух активных SIM)* — Последовательно применяет настройки ко всем активным SIM-картам.
- **«Применять автоматически при запуске»** *(в карточке **«Параметры»**)* — Рекомендуется на Android 16 QPR2+ и Android 17+. Базовый **VoLTE и точки доступа APN** сохраняются в `telephony.db` постоянно, тогда как сессионные параметры `CarrierConfig` (**VoWiFi**, **5G / VoNR**, **IMS User-Agent от Samsung S26**, **Cross-SIM**) очищаются при выключении устройства. При включённом параметре приложение ожидает подключения к Wi-Fi после загрузки, обновления приложения или замены SIM / eSIM, автоматически запускает Отладку по Wi-Fi и восстанавливает конфигурацию в фоновом режиме (при установке другой SIM-карты переопределение слота очищается автоматически).
- **«Отключать Отладку по Wi-Fi при простое»** *(в карточке **«Параметры»**, по умолчанию выключено)* — Устанавливает `adb_wifi_enabled = 0` при выходе из приложения, после 60 секунд бездействия и сразу после фонового применения. Снижает расход заряда батареи и скрывает системное уведомление об отладке. Требует включённого разрешения **«Всегда разрешать в этой сети»** в настройках Отладки по Wi-Fi. На Android 12–17 при нажатии **«Применить»** отладка запускается автоматически (статус **«Ожидание — Отладка по Wi-Fi остановлена (включается при применении)»**). На Android 18+ система запрещает автоматический запуск (`MANAGE_DEBUGGING`). Приложение по-прежнему отключает отладку через оболочку ADB при выходе и после фонового применения. Включайте Отладку по Wi-Fi вручную перед следующим применением или после перезагрузки.
- **«Проверка интернета (Captive Portal)»** *(раскрывающаяся карточка)* — Задаёт глобальные серверы проверки подключения `captive_portal_http_url` и `captive_portal_https_url` (`generate_204`) в `Settings.Global` с глобальными пресетами (**Google**, **Cloudflare**, **GrapheneOS**), пресетами для КНР / OEM (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), проверкой среднего отклика **«Тест (204)»** в мс по серии запросов и автоопределением системных оверлеев `NetworkStack`. Сохраняется после перезагрузки.
- **«Язык»** *(кнопка в правом верхнем углу)* — Переключает язык интерфейса приложения между 15 локализациями.

---

### Устранение неполадок (FAQ)

<details>
<summary><b>1. После нажатия «Применить» сохраняется статус «IMS: не зарегистрирован». Что проверить?</b></summary>

1. Убедитесь, что **услуга VoLTE подключена на вашем номере у оператора** (через приложение оператора, USSD-команду или службу поддержки).
2. Проверьте, что устройство зарегистрировано в сети **4G (LTE) или 5G** (**«Настройки SIM» → Предпочтительный тип сети**).
3. Если оператор не поддерживает вызовы по Wi-Fi, снимите флажок **«VoWiFi (вызовы по Wi-Fi и значок)»** и нажмите **«Применить»**.
4. Включите **Режим полёта** на 5–10 секунд и выключите его для повторной регистрации в сети.
5. Замените устаревшую SIM-карту (выпущенную более 7–10 лет назад без апплетов USIM/ISIM) в салоне оператора.
</details>

<details>
<summary><b>2. Сохраняются ли настройки после перезагрузки телефона вне зоны Wi-Fi?</b></summary>

- **Базовый VoLTE (вызовы 4G) и все точки доступа APN (`Internet`, `IMS`, `MMS`, `XCAP`) сохраняются после перезагрузки** на всех версиях Android (включая Android 16 QPR2 и Android 17) без подключения к Wi-Fi, так как записываются в постоянную базу `telephony.db`.
- **На Android 12–15 и Android 16 (до QPR2):** Все параметры сохраняются постоянно (`[persistent]` в журнале).
- **На Android 16 QPR2+ и Android 17:** При выключении сбрасываются только сессионные параметры `CarrierConfig` (**VoWiFi**, **5G / VoNR**, **IMS User-Agent от Samsung S26**, **Cross-SIM**, **ViLTE**, **значок LTE+**). При включённой опции **«Применять автоматически при запуске»** приложение восстанавливает их через несколько секунд после подключения к доверенной сети Wi-Fi.
</details>

<details>
<summary><b>3. В карточке «Локальный канал ADB» указано «Не подключено» после ранее выполненного сопряжения. Нужно ли вводить код заново?</b></summary>

**Нет.** Ключ сопряжения уже сохранён в памяти устройства:
1. Подключитесь к сети Wi-Fi, для которой было выдано разрешение **«Всегда разрешать в этой сети»**, и нажмите **«Проверить»**.
2. Если Android отключил Отладку по Wi-Fi после перезагрузки, нажатие **«Проверить»** в доверенной сети Wi-Fi запустит её автоматически.
3. Повторное сопряжение с 6-значным кодом требуется только после нажатия **«Забыть все устройства»** в меню Отладки по Wi-Fi или переустановки приложения.
</details>

<details>
<summary><b>4. Статус «IMS: зарегистрирован», VoLTE работает, но вызовы по Wi-Fi (VoWiFi) не активны.</b></summary>

1. Нажмите **«Настройки SIM»** → **«Вызовы по Wi-Fi»**.
2. Включите переключатель и выберите режим **«Предпочтительно вызовы по Wi-Fi»**.
3. Для проверки включите **Режим полёта**, включите **Wi-Fi** и выполните тестовый вызов.
</details>

<details>
<summary><b>5. Влияет ли приложение на работу Google Wallet, банковских клиентов и обновлений OTA?</b></summary>

**Нет.** Приложение не использует Root-доступ, не разблокирует загрузчик, не изменяет системный раздел `/system` и не выполняет сетевых подключений к внешним серверам (обмен данными выполняется строго внутри устройства через `127.0.0.1`). Google Play Integrity, Google Wallet, банковские приложения и системные обновления OTA работают без ограничений. После установки ежемесячного обновления OTA откройте приложение при подключённом Wi-Fi и нажмите **«Применить»**.
</details>

<details>
<summary><b>6. Как восстановить заводские настройки по умолчанию?</b></summary>

1. Откройте приложение при состоянии канала ADB **«Подключено»** (или **«Ожидание»**) и нажмите **«Сбросить»** в карточке SIM-карты.
2. Либо удалите приложение, перезагрузите устройство и выберите **«Настройки по умолчанию»** в меню **Настройки → Сеть и интернет → SIM-карты → Точки доступа (APN)**.
</details>

---

### Техническая архитектура: предотвращение 30-минутной блокировки после перехода в 3G

1. **Причина 30-минутной блокировки VoLTE при кратковременном переходе в 3G:**
   - В заводской базе Pixel (`CarrierSettings` → `others.pb`) для несертифицированных операторов отсутствует точка доступа `type="ims"`. При ручном создании APN в настройках Android скрытые столбцы битовых масок радиосетей остаются равными `0` (разрешены все сети, включая 2G и 3G).
   - Когда `CarrierConfig` активирует VoLTE без ограниченного профиля `ims`, служба `DataProfileManager` формирует профиль `DEFAULT IMS` с маской `0`, допускающей **2G (`GPRS/EDGE`) и 3G (`UMTS/HSPA+`)**.
   - При кратковременном переходе в сеть **3G** (лифт, метро, подземный паркинг) Android запрашивает сессию `IMS PDN` в 3G. Узлы 3G не обслуживают голосовой IMS и возвращают пустой список прокси-серверов: **`P-CSCF = []` (`invalid P-CSCF address`)**.
   - Служба модема Tensor (`ShannonImsService`) активирует блокировку **`BLOCK_PDN_BY_INVALID_PCSCF = 1`** на **`1 800 000 мс` (30 минут активного времени CPU, или 30–90 минут в спящем режиме)**. Регистрация VoLTE и VoWiFi остаётся заблокированной даже после возврата в зону уверенного приёма 4G/5G или Wi-Fi.

2. **Исключение 2G/3G через битовые маски `ApnProvisioner`:**
   При записи постоянного профиля `ims` в `content://telephony/carriers` компонент `ApnProvisioner` синхронно устанавливает три столбца битовых масок (`network_type_bitmask`, `lingering_network_type_bitmask` и RIL-маску `bearer_bitmask`), **исключая радиотехнологии 2G и 3G**:
   - **`LTE_WIFI`** (поддержка VoLTE и VoWiFi):
     - `network_type_bitmask = 659456` (`LTE 4096 | IWLAN 131072 | NR 524288`)
     - `bearer_bitmask = 663552` (`RIL_LTE 8192 | IWLAN 131072 | NR 524288`)
   - **`LTE_ONLY`** (только VoLTE, без шлюза VoWiFi `ePDG`):
     - `network_type_bitmask = 528384` (`LTE 4096 | NR 524288` — исключает `IWLAN` для предотвращения повторных попыток IKEv2)
     - `bearer_bitmask = 532480` (`RIL_LTE 8192 | NR 524288`)
   - **`WIFI_ONLY`**:
     - `network_type_bitmask = 131072` / `bearer_bitmask = 131072` (только `IWLAN`)

   При переходе устройства в 3G или 2G система штатно завершает сессию `ims` без запроса `P-CSCF` в 3G и восстанавливает регистрацию VoLTE за 1–2 секунды после возврата в сеть 4G/5G.

3. **Защита при смене сети `4G → 3G` у операторов с `wildcard-APN` (`ShannonImsService`):**
   Если во время запроса LTE-сессии `ims` сигнал переходит из 4G в 3G, 3G-шлюз с `wildcard-APN` может вернуть `P-CSCF = []`. Этот пустой ответ успевает поступить в `ShannonImsService` до завершения 3G-сессии (`RAT_NOT_ALLOWED`). Для несертифицированных у Google SIM на Pixel 6–10 (`ImsStack.SHANNON`) класс `Config` устанавливает `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. Он также задаёт `vendor.ims.carrier_timer_timeout_for_blocking_pdn_by_invalid_pcscf_msec_int` равным `reg_retry_base_time` из прошивки Samsung S26 (`30 000 мс` по умолчанию вместо `1 800 000 мс`).

---

### Внутреннее устройство и сборка из исходного кода

- Включает клиент ADB over TLS + SPAKE2 на Java/Kotlin (`kadb` + `BouncyCastle`) для подключения к `127.0.0.1` и запуска `ShellApplier` (`app_process` на Android 12–13 + временное повышение `CarrierPrivileges` для записи APN на Android 12) либо `VolteInstrumentation` (`--no-hidden-api-checks --no-restart` на Android 14–17+).
- Получает привилегии `shell` через `UiAutomation` с флагами `FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES | FLAG_DONT_USE_ACCESSIBILITY` (сохраняя работу служб специальных возможностей). Выдаёт разрешение `WRITE_SECURE_SETTINGS` для управления `adb_wifi_enabled`, обновляет `content://telephony/carriers` и постоянные столбцы `siminfo`, переопределяет `CarrierConfigManager` и считывает статус через `ImsQueryTool` (`ICarrierConfigLoader` + `ImsMmTelManager`).
- Собирается без Gradle скриптом `./build.sh` (`aapt2 → javac → r8 → zipalign → apksigner`) и `.github/workflows/build.yml`:

```sh
./build.sh    # создаёт pixel-ims-apn-tuner.apk
```

#### Обновление базы операторов (`generate-carrier-db.py`)

Файл `res/raw/carrier_db.json` уже включён в репозиторий; файлы прошивок для сборки APK не требуются. Для повторной генерации базы из новых выпусков прошивок с помощью [`generate-carrier-db.py`](./generate-carrier-db.py) (стандартный Python 3 без внешних пакетов):

<details>
<summary><b>Необходимые входные файлы и способы их получения</b></summary>

1. **Файлы Google Pixel** (`./firmware/pixel/CarrierSettings/`):
   - Необходимые файлы: `carrier_list.pb`, `others.pb` и все профили `*.pb`.
   - **Способ А — Копирование со смартфона Google Pixel по USB ADB (без Root):**
     ```sh
     mkdir -p firmware/pixel
     adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings
     ```
   - **Способ Б — Извлечение из официального образа Google Pixel (Factory Image / OTA):**
     Скачайте образ на странице [developers.google.com/android/images](https://developers.google.com/android/images), распакуйте `product.img` (`payload-dumper-go` + `fsck.erofs --extract=...` или `7z`) и скопируйте каталог `etc/CarrierSettings/` в `firmware/pixel/CarrierSettings/`.

2. **Файлы Samsung One UI на модеме Exynos / Shannon** (`./firmware/samsung/`):
   - Необходимые файлы: `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json` и `apns-conf.xml` (а также необязательные `ts32profileupdate.json`, `epdg_apns_conf.xml` и `build.prop`).
   - **Способ А — Копирование со смартфона Samsung Galaxy Exynos/Shannon (S24 / S25 / S26 индекса `B`, без Root):**
     ```sh
     mkdir -p firmware/samsung
     adb pull /system/etc/apns-conf.xml firmware/samsung/
     adb pull /system/etc/epdg_apns_conf.xml firmware/samsung/
     adb pull /system/build.prop firmware/samsung/
     adb pull /system/priv-app/imsservice/imsservice.apk /tmp/imsservice.apk
     unzip -j /tmp/imsservice.apk "res/raw/mnomap.json" "res/raw/imsswitch.json" "res/raw/imsprofile.json" "res/raw/globalsettings.json" -d firmware/samsung/
     ```
   - **Способ Б — Извлечение из официального архива прошивки Samsung:**
     Скачайте прошивку модели Exynos/Shannon (например, `SM-S942B` региона `EUX`) через `Bifrost` или `samloader`, распакуйте `AP_*.tar.md5` → `lz4 -d super.img.lz4 super.img` → `lpunpack` `system.img` и извлеките `system/etc/apns-conf.xml`, `system/etc/epdg_apns_conf.xml`, `system/build.prop`, а также файлы `res/raw/{mnomap,imsswitch,imsprofile,globalsettings}.json` из `system/priv-app/imsservice/imsservice.apk`.

3. **Генерация базы и пересборка APK:**
   ```sh
   ./generate-carrier-db.py --update   # записывает res/raw/carrier_db.json
   ./build.sh                          # собирает pixel-ims-apn-tuner.apk
   ```
   > **Внимание:** Файлы прошивок в `./firmware/` являются собственностью Google и Samsung. Храните их только локально (`./firmware/` добавлена в `.gitignore`).
</details>

---

### Благодарности и использованные наработки

**Собственная разработка проекта:** Концепция автоматической записи постоянных **операторских профилей APN для IMS** (`Internet`, `IMS` с защитой от блокировки `invalid P-CSCF` в 3G, `MMS`, `XCAP`) и построение базы `CARRIER_DB` путём сопоставления базы `CarrierSettings` Google Pixel с прошивкой Samsung Galaxy S26 (на том же семействе модемов Shannon) являются авторской разработкой данного проекта.

В части локального канала ADB и механизмов переопределения `CarrierConfig` проект опирается на решения открытого сообщества:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Автономная архитектура локальной петли Отладки по Wi-Fi + `UiAutomation` и сборка скриптом `build.sh` без Gradle.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Переопределение `CarrierConfig` на Pixel, подмена `ims.ims_user_agent_string`, безопасные флаги `UiAutomation` для служб специальных возможностей и поддержка Dual-SIM.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — Привилегированная `Instrumentation` (`--no-restart`), ключи обхода проверок MMTEL/Entitlement для Android 14–17 и автоматическая выдача разрешений.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Автоматический запуск Отладки по Wi-Fi (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), отложенное применение при запуске по Wi-Fi (`JobScheduler`), изолированный запуск на Android 12–13 и чтение флагов `ICarrierConfigLoader`.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — Параметр `--no-hidden-api-checks`, переключатель ViLTE, переход в системные настройки SIM и пакетное применение для всех SIM.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** и **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Встроенный клиент ADB over TLS / SPAKE2 и доступ к скрытым API Android.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) и **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Спецификация открытых профилей **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) и описание глобального механизма резервного VoLTE.

---

## Лицензия

[MIT](./LICENSE) — основано на [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
