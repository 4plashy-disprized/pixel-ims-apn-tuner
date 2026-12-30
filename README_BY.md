# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [**Беларуская**](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Наладжванне пастаянных аператарскіх пунктаў доступу APN і актывацыя VoLTE, VoWiFi, VoNR ды 5G NSA/SA на Google Pixel 6–11 і сумяшчальных прыладах Android 12–17+ (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS і LineageOS). Правы Root, камп'ютар і староннія праграмы (Shizuku) не патрабуюцца.**

📦 Спампаваць: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Здымкі экрана

<p align="center">
  <img src="./screenshots/be.png" alt="Pixel IMS &amp; APN Tuner — IMS: зарэгістраваны (VoWiFi)" width="320">
</p>

---

### Прызначэнне праграмы

Смартфоны Google Pixel актывуюць VoLTE, VoWiFi і 5G па змаўчанні толькі для аператараў з афіцыйнага пераліку сертыфікацыі Google. Пры ўсталёўцы SIM-карты несертыфікаванага аператара (напрыклад, A1, МТС, life:) у Беларусі або аператараў іншых краін) узнікаюць наступныя абмежаванні:

- **Падчас галасавога выкліку спыняецца перадача мабільных даных**, а прылада пераключаецца ў сетку **3G або 2G** (ці выклік завяршаецца з памылкай у рэгіёнах без пакрыцця 3G).
- **У сістэмных наладах SIM-карты адсутнічаюць пераключальнікі VoLTE, выклікаў па Wi-Fi (VoWiFi) і 5G.**
- **Рэгістрацыя VoLTE блакуецца на 30 хвілін пасля кароткага пераходу ў 3G** (напрыклад, у ліфце, метро або падземным паркінгу) з-за памылкі `invalid P-CSCF`. Пры адсутнасці выдзеленых профіляў `ims`, `xcap` і `mms` не працуюць MMS, пераадрасацыя выклікаў і VoWiFi.
- **Серверы некаторых аператараў адхіляюць загаловак SIP `User-Agent`** несертыфікаваных прылад Google Pixel, нягледзячы на поўную сумяшчальнасць мадэмаў Pixel 6–10 (Samsung Shannon) і Pixel 11 (MediaTek M90 / AOSP `ImsStack`) са стандартамі 3GPP IMS.

**Pixel IMS & APN Tuner** ухіляе гэтыя абмежаванні ў адной аўтаномнай праграме (~800 КБ):
- **Убудаваная база аператараў (`1 902` профілі: `964` MNO + `938` MVNO; на Pixel — `877` несертыфікаваных профіляў з вызначэннем па `SPN`, `GID1` і `IMSI`):** Сфарміравана на аснове прашыўкі **Samsung Galaxy S26** і абнаўленняў GSMA TS.32 (`ts32profileupdate.json`). Запісвае пастаянныя профілі **Internet, IMS, MMS і XCAP APN** з бітавымі маскамі радыёсетак, якія выключаюць блакіроўку ў 3G.
- **Поўны набор параметраў сігналізацыі IMS:** Наладжвае адрасы і парты сервераў `XCAP` і `BSF` (GBA), рэзерваванне `ISIM`/`USIM`, URI трохбаковых канферэнцый VoLTE, SMS і USSD праз IMS, абарону ўтрымання выкліку `RTP`/`RTCP`, параметры `SIP`/`IPsec`/`GRUU`/экстраных выклікаў `5G NR`/`single-SA ePDG` (для Pixel 11) і таймеры SIP `reg_expires`.
- **Актывацыя функцый IMS і 5G:** Уключае VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE і рэзервовыя выклікі Cross-SIM. Пры неабходнасці ўсталёўвае **IMS User-Agent ад Samsung S26** (уключаючы індывідуальныя шаблоны для `75` MNO і `57` MVNO).
- **Захаванне цэласнасці сістэмы:** Працуе лакальна без Root-доступу, разблакіроўкі загрузчыка, ПК і Shizuku. Google Wallet, банкаўскія праграмы і сістэмныя абнаўленні OTA працуюць штатна.

---

### Хуткі старт

#### Працэдура 1. Першасная налада (аднаразовае спалучэнне)

1. Падключыце прыладу да сеткі Wi-Fi (хатняй, офіснай або пункта доступу іншага смартфона).
   > **Заўвага:** Актыўнае падключэнне да Wi-Fi патрабуецца толькі для запуску «Адладкі па Wi-Fi». Пасля прымянення налад VoLTE і 5G працуюць праз мабільную сетку без Wi-Fi.
2. Адкрыйце **Налады → Аб тэлефоне** і націсніце **7 разоў на «Нумар зборкі»** для ўключэння раздзела **Для распрацоўшчыкаў**.
3. Адкрыйце **Налады → Сістэма → Для распрацоўшчыкаў → Адладка па Wi-Fi** і ўключыце пераключальнік.
4. Адзначце **«Заўсёды дазваляць у гэтай сетцы»** ў сістэмным запыце і націсніце **Дазволіць**.
   > **Заўвага для OEM-прашывак:** На **Xiaomi MIUI / HyperOS** дадаткова ўключыце **«Адладка па USB (Налады бяспекі)»** у раздзеле «Для распрацоўшчыкаў». На **ColorOS / OxygenOS / Realme UI** уключыце **«Адключыць маніторынг дазволаў»**.
5. Адкрыйце **Pixel IMS & APN Tuner** і дайце запытаныя дазволы (Тэлефон, Апавяшчэнні, а на Android 17+ — Прылады паблізу / Лакальная сетка).
6. Націсніце **«Пачаць спалучэнне»** ў картцы **«Лакальны канал ADB»**. Праграма выведзе апавяшчэнне і адкрые меню **Адладка па Wi-Fi**.
7. Націсніце **«Падключыць прыладу з дапамогай кода падключэння»**. Не закрывайце дыялогавае акно з 6-значным кодам.
8. Адкрыйце панэль апавяшчэнняў, націсніце **«Увесці код»** у апавяшчэнні праграмы, увядзіце 6 лічбаў і націсніце кнопку адпраўкі.
9. Вярніцеся ў праграму і ўпэўніцеся, што ў картцы **«Лакальны канал ADB»** адлюстроўваецца стан **«Падключана — гатова да ўжывання»**.

#### Працэдура 2. Стандартная праца

1. Праверце картку SIM-карты. Рэкамендаваныя для вашага аператара функцыі выбраны аўтаматычна.
2. Націсніце **«Ужыць»** (або **«Ужыць да ўсіх SIM»** пры выкарыстанні дзвюх SIM-карт).
3. Пачакайце 3–5 секунд і ўпэўніцеся, што адлюстроўваюцца радкі **«IMS: зарэгістраваны»** і **«Актыўныя функцыі: VoLTE, …»**.
4. Пры ўключэнні **VoWiFi** націсніце **«Налады SIM»** → **«Выклікі па Wi-Fi»**, уключыце пераключальнік і выберыце рэжым выклікаў.

---

### Даведнік індыкатараў, параметраў і кнопак

#### Індыкатары стану ў картцы SIM-карты

- **`Профіль базы: <Аператар> (<MCCMNC>) · <Рэжым> / <Сцягі>`** — SIM-карта распазнана ва ўбудаванай базе з 1 902 профіляў (`964` MNO + `938` MVNO; на Pixel — `877`). Абазначэнні сцягоў:
  - `LTE_WIFI`: Падтрымка VoLTE і VoWiFi.
  - `LTE_ONLY`: Падтрымка толькі VoLTE.
  - `EVS`: Падтрымка аўдыякодэка 3GPP EVS (HD+ Voice).
  - `USSI`: Падтрымка USSD-каманд праз IMS.
  - `ePDG`: Наяўнасць профілю `Iwlan` / `ePDG` IKEv2 ад Samsung S26.
  - `MVNO`: Супадзенне правіла віртуальнага аператара па `SPN`, `GID1` або `IMSI`.
- **`Сертыфікаваны аператар Google (заводскі профіль)`** — Аператар мае афіцыйны профіль Google `CarrierSettings` на Pixel. Функцыі, актыўныя ў заводскім профілі, абаронены пазнакай `(сістэмны профіль)`. Падмена User-Agent Samsung S26 і запіс APN адключаны. Адсутныя функцыі (`5G NSA/SA`, `VoNR`, `ViLTE`, `LTE+`) прымяняюцца кропкавай дэльтай без змены штатных параметраў ePDG, XCAP, кодэкаў і MTU.
- **`Стандартны профіль GSMA #4 / #6 (заводскі інтэрнэт-APN захаваны)`** — Аператар адсутнічае ў базе і не сертыфікаваны Google. Ужываецца эталонная канфігурацыя **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) Profile #4 (VoLTE) / Profile #6 (VoWiFi)** ([даведка Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, рэзерв `ISIM`/`USIM`, 18-гадзінны `Iwlan` rekey і таймеры NAT-T/DPD). Існуючыя інтэрнэт- і MMS-профілі APN захоўваюцца без змен, а ў картцы даступны пераключальнік **«Стандартны APN 3GPP „ims“»**.
- **`IMS: зарэгістраваны (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: не зарэгістраваны`** — Паказвае стан рэгістрацыі на серверы IMS аператара і актыўную радыётэхналогію ў рэальным часе.
- **`Актыўныя функцыі: ...`** — Паказвае дзеючыя сістэмныя сцягі наўпрост са службы `CarrierConfigLoader` (напрыклад, `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Неактыўныя сцяжкі з пазнакай `(сістэмны профіль)`** — Пазначаюць функцыі, ужо ўключаныя ў заводскім профілі Google, прадухіляючы іх выпадковае адключэнне.

#### Асноўныя параметры SIM-карты

| Параметр | Прызначэнне |
| :--- | :--- |
| **VoLTE (выклікі 4G)** | Уключае галасавыя выклікі HD Voice у сетцы 4G LTE без пераключэння ў 3G/2G і захоўвае мабільныя даныя падчас размовы. Рэкамендуецца для ўсіх сетак LTE. |
| **VoWiFi (выклікі па Wi-Fi і значок)** | Забяспечвае выклікі і SMS праз сетку Wi-Fi пры слабым або адсутным сотавым сігнале. Па змаўчанні выстаўляе прыярытэт **«Выклікі праз Wi-Fi»** з захаваннем ручнога выбару ў наладах SIM. Прымяняе аператарскія параметры **`Iwlan` / `ePDG` IKEv2** (`214` профіляў з `epdg_apns_conf.xml` Samsung S26: выдзеленыя FQDN/IP шлюзаў ePDG, `DEVICE_IDENTITY` IMEI, групы DH `MODP 3072/4096`, Child SA PFS і таймеры IKE/ESP rekey) для несертыфікаваных Google сетак. |
| **VoNR (выклікі 5G)** | Выконвае галасавыя выклікі непасрэдна ў сетцы 5G NR без пераходу ў 4G LTE. |
| **5G NSA/SA і шкала сігналу NR** | Актывуе рэжымы **5G NSA і 5G SA** (`[1, 2]`), адкрывае бітавыя маскі NR (`USER` / `CARRIER`) і рэжым `EN-DC`, забараняе стэку IMS адключаць 5G SA без VoNR (`ims.sa_disable_policy_int = 0`) і выраўноўвае парогі індыкатара сігналу **5G NR (`SS-RSRP`)** са стандартнай шкалой 4G LTE (`[-128, -118, -108, -98]` дБм). |
| **Пункты доступу APN аператара (Internet, IMS, MMS, XCAP · 1902)** | Запісвае правераныя профілі APN ад Samsung S26 (`Internet`, `MMS`, `IMS` з маскамі 4G/5G/IWLAN і `XCAP`), уключаючы сінхранізаваны L3 **`MTU` (`mtu`, `mtu_v4`, `mtu_v6`)** на Android 13–17. **Захоўваецца пастаянна пасля перазагрузкі.** |
| **Стандартны APN 3GPP «ims» (IPv4v6, 4G/5G/Wi-Fi)** | Адлюстроўваецца толькі для невядомых аператараў на профілі GSMA. Стварае стандартны пункт доступу `ims` без змены існуючых профіляў Internet і MMS. |

#### Дадатковыя параметры (`Дадаткова ▸`)

| Параметр | Прызначэнне |
| :--- | :--- |
| **IMS User-Agent ад Samsung S26** | Усталёўвае загаловак SIP `User-Agent` сертыфікаванага **Samsung Galaxy S26** (`75` шаблонаў MNO, `57` шаблонаў MVNO і базавы профіль S26). Ухіляе адмову ў рэгістрацыі IMS у аператараў з праверкай мадэлі прылады. Уключаецца аўтаматычна толькі пры наяўнасці індывідуальнага `User-Agent` аператара ў базе. |
| **Аўдыякодэк EVS (HD+ Voice)** | Наладжвае аператарскі профіль **3GPP EVS (`nb-swb` да 32 кГц, `5.9–24.4 кбіт/с`)** з `imsprofile.json` і `ts32profileupdate.json` Samsung S26 на **Pixel 6–10 (`ShannonImsService`)** і **Pixel 11 (`com.android.imsstack` / MediaTek M90)** з рэзервовым пераходам на `AMR-WB` / `AMR-NB`. Задае парог **SIP `UDP → TCP` MTU (`mss_size`, не больш за `1200` байт у VoWiFi)**, абарону ўтрымання выкліку **`RTP`/`RTCP`**, транспарт **`SIP` / `IPsec` / шыфры / `GRUU`** (Pixel 11) і таймеры **SIP (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Уключаецца аўтаматычна для `417` профіляў з падтрымкай EVS (`302` MNO + `115` MVNO). |
| **ViLTE (відэавыклікі 4G/5G)** | Уключае падтрымку аператарскіх відэавыклікаў у штатнай праграме «Тэлефон». Наладжвае арыентацыю відэа 3GPP CVO (`urn:3gpp:video-orientation`) і перыядычныя ключавыя кадры H.264 на Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi у роўмінгу** | Дазваляе працу выклікаў па Wi-Fi у міжнародным роўмінгу і адкрывае выбар рэжыму роўмінгу ў наладах SIM. |
| **Кіраванне выклікамі праз IMS (UT / XCAP)** | Забяспечвае наладу пераадрасацыі, чакання і забароны выклікаў праз 4G, 5G і Wi-Fi (`XCAP`) без пераходу ў 2G/3G (з адрасамі і партамі сервераў `XCAP` / `BSF`, URI канферэнцый VoLTE і SMS паверх IMS). |
| **Каманды USSD праз IMS (рэзерв 3G)** | Адпраўляе запыты USSD праз 4G, 5G і VoWiFi (`USSD_OVER_IMS_PREFERRED`) з аўтаматычным пераходам на 3G/2G пры недаступнасці IMS. |
| **Рэзервовыя выклікі праз другую SIM (Cross-SIM)** | На прыладах з дзвюма SIM-картамі маршрутызуе выклікі і SMS першай SIM-карты (пры адсутнасці сігналу) праз мабільныя даныя другой SIM-карты. |
| **Агрэгацыя частот і значок LTE+ / 4G+** | Адключае схаваны парог шырыні паласы Pixel для адлюстравання значка `LTE+` / `4G+` пры актыўнай агрэгацыі частот і ўключае вузел `LTE_CA_ENABLEMENT` (`12300`) у Samsung Shannon RIL на Tensor (Pixel 6–10). |
| **Значок 4G / 4G+ (замест LTE)** | Замяняе `LTE` на `4G` / `4G+` у радку стану (`show_4g_for_lte_data_icon_bool = true`). |
| **Значок 5G+ (NR Advanced у Sub-6)** | Наладжвае AOSP `NetworkTypeController` (`5g_icon_configuration_string`, глабальныя палосы Sub-6 `NgranBands`, парог паласы NR `>= 40 МГц`, падтрымку 5G SA, абыход `PCO` і ўтрыманне ў `RRC_IDLE`) для адлюстравання `5G+` у Sub-6 TDD (`n41`/`n77`/`n78`/`n79`) і пры агрэгацыі 5G NR-CA. |
| **Рэжым выклікаў па Wi-Fi** | Наўпрост задае прыярытэт `ImsMmTelManager` (**Па змаўчанні**, **Прыярытэт Wi-Fi**, **Прыярытэт мабільнай сеткі** або **Толькі Wi-Fi**). |
| **Імя аператара на экране** | Задае ўласную назву сеткі (`carrier_name_string`) у радку стану і на экране блакіроўкі (зручна для MVNO і eSIM). |
| **Разблакаваць ручное рэдагаванне APN** | Адкрывае стварэнне і рэдагаванне пунктаў доступу APN у сістэмных наладах SIM. |

#### Кнопкі дзеянняў і картка «Параметры»

- **«Ужыць»** — Запісвае выбраную канфігурацыю для гэтай SIM-карты і запускае перарэгістрацыю IMS.
- **«Скінуць»** — Выдаляе ўсе перавызначэнні для SIM-карты, аднаўляе заводскія APN і сістэмны профіль па змаўчанні.
- **«Налады SIM»** — Адкрывае сістэмны экран налад выбранай SIM-карты.
- **«Ужыць да ўсіх SIM»** *(пры дзвюх актыўных SIM)* — Паслядоўна прымяняе налады да ўсіх актыўных SIM-карт.
- **«Прымяняць аўтаматычна пасля запуску»** *(у картцы **«Параметры»**)* — Рэкамендуецца на Android 16 QPR2+ і Android 17+. Пункты доступу **APN** (і базавы **VoLTE на Pixel 6–10**) захоўваюцца ў `telephony.db` пастаянна, а сесійныя параметры `CarrierConfig` (**VoLTE на Pixel 11+**, **VoWiFi**, **5G / VoNR**, **IMS User-Agent ад Samsung S26**, **Cross-SIM**) ачышчаюцца пры выключэнні. Пры ўключаным параметры праграма аднаўляе канфігурацыю па Wi-Fi пасля запуску, сістэмнага абнаўлення OTA, абнаўлення праграмы, замены SIM / eSIM або знешняга скіду `CarrierConfig` (напрыклад, пасля выхаду з меню `*#*#4636#*#*`). Адладка па Wi-Fi запускаецца аўтаматычна, а пры ўсталёўцы іншай SIM-карты перавызначэнне слота ачышчаецца.
- **«Адключаць Адладку па Wi-Fi пры прастоі»** *(у картцы **«Параметры»**, па змаўчанні выключана)* — Выстаўляе `adb_wifi_enabled = 0` пры выхадзе з праграмы, пасля 60 секунд бяздзейнасці і пасля фонавага ўжывання. Зніжае расход батарэі і хавае сістэмнае апавяшчэнне. Патрабуе дазволу **«Заўсёды дазваляць у гэтай сетцы»**. На Android 12–17 пры націску **«Ужыць»** адладка запускаецца аўтаматычна (стан **«Чаканне — Адладка па Wi-Fi спынена (уключаецца пры ўжыванні)»**). На Android 18+ сістэма забараняе аўтаматычны запуск (`MANAGE_DEBUGGING`). Праграма па-ранейшаму адключае адладку праз абалонку ADB пры выхадзе і пасля фонавага ўжывання. Уключайце Адладку па Wi-Fi уручную перад наступным ужываннем або пасля перазагрузкі.
- **«Праверка інтэрнэту (Captive Portal)»** *(раскрыўная картка)* — Задае глабальныя серверы праверкі доступу ў інтэрнэт `captive_portal_http_url` і `captive_portal_https_url` (`generate_204`) у `Settings.Global` з глабальнымі прэсетамі (**Google**, **Cloudflare**, **GrapheneOS**), прэсетамі КНР / OEM (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), праверкай сярэдняга водгуку **«Тэст (204)»** па серыі запытаў і вызначэннем аверлеяў `NetworkStack`. Захоўваецца пасля перазагрузкі.
- **«Мова»** *(кнопка ўверсе справа)* — Пераключае мову інтэрфейсу праграмы паміж 15 лакалізацыямі.
- **«Дыягностыка»** *(кнопка ў картцы **«Журнал»**)* — Фарміруе лакальную справаздачу з аўтаматычнай праверкай праблем (канфліктуючыя IMS-утыліты, адключаныя сістэмныя пакеты, зверка пераключальнікаў з фактычным `CarrierConfig`, стан `siminfo` / MMTel, допуск 5G NR / EN-DC і актыўныя палосы, актыўныя PDN-сесіі, спіс APN і падзеі IMS/IWLAN/радыёмодуля) для прагляду, капіявання, адпраўкі `.txt` або адкрыцця формы GitHub Issues у браўзеры (у адпаведнасці з GDPR: без аўтаматычнай выгрузкі; нумары тэлефонаў, IMSI, ICCID, IMEI/EID, асабістыя дамены, IP і ID сот хаваюцца лакальна).
- **«Праверыць абнаўленне»** *(кнопка ўнізе экрана)* — Запытвае апошні рэліз на GitHub па HTTPS выключна па націску (без фонавага сеткавага трафіку) і адкрывае старонку спампоўкі пры наяўнасці новай версіі.

---

### Ухіленне непаладак (FAQ)

<details>
<summary><b>1. Пасля націску «Ужыць» захоўваецца стан «IMS: не зарэгістраваны». Што праверыць?</b></summary>

1. Упэўніцеся, што **паслуга VoLTE падключана на вашым нумары ў аператара** (праз праграму аператара, USSD-каманду або службу падтрымкі).
2. Праверце, што прылада зарэгістравана ў сетцы **4G (LTE) або 5G**.
3. Калі аператар не падтрымлівае VoWiFi (напрыклад, толькі VoLTE), зніміце сцяжок **«VoWiFi (выклікі па Wi-Fi і значок)»** і націсніце **«Ужыць»**.
4. Уключыце **Рэжым палёту** на 5–10 секунд і выключыце яго.
</details>

<details>
<summary><b>2. Ці захоўваюцца налады пасля перазагрузкі тэлефона без Wi-Fi?</b></summary>

- **Усе пункты доступу APN (`Internet`, `IMS`, `MMS`, `XCAP`) і базавы VoLTE на Pixel 6–10 (`ShannonImsService`) захоўваюцца пасля перазагрузкі** без Wi-Fi (`telephony.db`).
- **На Android 12–15 і Android 16 (да QPR2):** Усе параметры захоўваюцца пастаянна (`[persistent]`).
- **На Android 16 QPR2+ і Android 17+:** Сесійныя параметры `CarrierConfig` (**VoLTE на Pixel 11+ (`com.android.imsstack`)**, **VoWiFi**, **5G / VoNR**, **Samsung S26 User-Agent**, **Cross-SIM**, **ViLTE**, **значкі LTE+ / 5G+**) ачышчаюцца пры выключэнні. Пакіньце праграму ўсталяванай з уключанай опцыяй **«Прымяняць аўтаматычна пасля запуску»** для аднаўлення па даверанай сетцы Wi-Fi.
</details>

<details>
<summary><b>3. У картцы «Лакальны канал ADB» пазначана «Не падключана» пасля ранейшага спалучэння. Ці патрэбна спалучаць нанова?</b></summary>

**Не.** Ключ спалучэння ўжо захаваны ў памяці прылады. Падключыцеся да даверанай сеткі Wi-Fi і націсніце **«Праверыць»** — праграма аўтаматычна ўключыць Адладку па Wi-Fi, калі сістэма адключыла яе пасля перазагрузкі.
</details>

<details>
<summary><b>4. Стан «IMS: зарэгістраваны», VoLTE працуе, але выклікі па Wi-Fi (VoWiFi) не актыўныя.</b></summary>

1. Націсніце **«Налады SIM»** → **«Выклікі па Wi-Fi»**.
2. Уключыце пераключальнік і выберыце рэжым **«Пераважна выклікі па Wi-Fi»**.
3. Для праверкі ўключыце **Рэжым палёту**, уключыце **Wi-Fi** і зрабіце тэставы выклік.
</details>

<details>
<summary><b>5. Ці ўплывае праграма на Google Wallet, банкаўскія праграмы і абнаўленні OTA?</b></summary>

**Не.** Праграма не выкарыстоўвае Root, не разблакуе загрузчык, не змяняе раздзел `/system` і не выконвае фонавых знешніх падключэнняў (ADB працуе лакальна праз `127.0.0.1`, а знешнія запыты адпраўляюцца толькі пры націску **«Тэст (204)»** або **«Праверыць абнаўленне»**). Бескантактавая аплата, банкі і абнаўленні OTA працуюць штатна.
</details>

<details>
<summary><b>6. Як аднавіць заводскія налады па змаўчанні?</b></summary>

Націсніце **«Скінуць»** у картцы SIM-карты пры стане канала ADB **«Падключана»** (або **«Чаканне»**), альбо выдаліце праграму, перазагрузіце прыладу і скіньце APN да стандартных у наладах SIM.
</details>

---

### Тэхнічная архітэктура: прадухіленне 30-хвіліннай блакіроўкі пасля пераходу ў 3G

1. **Прычына блакіроўкі VoLTE пасля пераходу ў 3G:**
   - У заводскай базе Pixel (`others.pb`) для несертыфікаваных аператараў адсутнічае профіль `type="ims"`, а пры ручным стварэнні APN схаваныя бітавыя маскі застаюцца роўнымі `0` (усе сеткі, уключаючы 2G і 3G).
   - Пры кароткім пераходзе ў **3G** (ліфт, метро, паркінг) Android запытвае сесію `IMS PDN` паверх 3G, атрымлівае пусты адрас `P-CSCF = []`, і служба `ShannonImsService` уключае блакіроўку **`BLOCK_PDN_BY_INVALID_PCSCF = 1` на 30 хвілін актыўнага часу CPU (30–90 хвілін)**.
2. **Выключэнне 2G/3G праз бітавыя маскі (`ApnProvisioner`):**
   Праграма запісвае ў `content://telephony/carriers` профіль `ims` з маскамі `network_type_bitmask`, `lingering_network_type_bitmask` і `bearer_bitmask`, якія **выключаюць 2G і 3G**:
   - **`LTE_WIFI`** (VoLTE + VoWiFi): `network_type_bitmask = 659456` (`LTE 4096 | IWLAN 131072 | NR 524288`), `bearer_bitmask = 663552`;
   - **`LTE_ONLY`** (толькі VoLTE, без шлюза VoWiFi `ePDG`): `network_type_bitmask = 528384` (`LTE 4096 | NR 524288`), `bearer_bitmask = 532480`;
   - **`WIFI_ONLY`**: `network_type_bitmask = 131072` (`IWLAN`).
   У сетцы 3G сесія `ims` штатна спыняецца без памылкі `invalid P-CSCF` і аднаўляецца за 1–2 секунды пасля вяртання ў 4G/5G.
3. **Абарона пры змене сеткі `4G → 3G` у аператараў з `wildcard-APN` (`ShannonImsService`):** калі падчас запыту LTE-сесіі `ims` сігнал пераходзіць з 4G у 3G, 3G-шлюз з `wildcard-APN` можа вярнуць `P-CSCF = []`. Гэты пусты адказ паспявае трапіць у `ShannonImsService` да завяршэння 3G-сесіі (`RAT_NOT_ALLOWED`). Для несертыфікаваных у Google SIM на Pixel 6–10 (`ImsStack.SHANNON`) клас `Config` усталёўвае `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. Ён таксама задае `vendor.ims.carrier_timer_timeout_for_blocking_pdn_by_invalid_pcscf_msec_int` роўным значэнню `reg_retry_base_time` з Samsung S26 (`30 000 мс` па змаўчанні замест `1 800 000 мс`).

---

### Зборка з зыходнага кода

```sh
./build.sh    # стварае pixel-ims-apn-tuner.apk
```

#### Абнаўленне базы аператараў (`generate-carrier-db.py`)

Файл `res/raw/carrier_db.json` ужо ўключаны ў рэпазіторый. Для паўторнай генерацыі базы праз [`generate-carrier-db.py`](./generate-carrier-db.py) (стандартны Python 3 без старонніх бібліятэк):

<details>
<summary><b>Неабходныя ўваходныя файлы і спосабы атрымання</b></summary>

1. **Файлы Google Pixel** (`./firmware/pixel/CarrierSettings/`): `carrier_list.pb`, `others.pb` і ўсе `*.pb`.
   - **З тэлефона Pixel праз ADB (без Root):** `adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`
   - **Альбо з афіцыйнага вобраза прашыўкі Pixel** ([developers.google.com/android/images](https://developers.google.com/android/images) → распакаваць `product.img` → `etc/CarrierSettings/`).
2. **Файлы Samsung One UI на мадэме Shannon** (`./firmware/samsung/`): `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json`, `apns-conf.xml` і (неабавязкова) `ts32profileupdate.json`, `epdg_apns_conf.xml` ды `build.prop`.
   - **З тэлефона Samsung Exynos/Shannon (S24/S25/S26 серыі `B`, без Root):**
     ```sh
     mkdir -p firmware/samsung
     adb pull /system/etc/apns-conf.xml firmware/samsung/
     adb pull /system/etc/epdg_apns_conf.xml firmware/samsung/
     adb pull /system/build.prop firmware/samsung/
     adb pull /system/priv-app/imsservice/imsservice.apk /tmp/imsservice.apk
     unzip -j /tmp/imsservice.apk "res/raw/mnomap.json" "res/raw/imsswitch.json" "res/raw/imsprofile.json" "res/raw/globalsettings.json" -d firmware/samsung/
     ```
   - **Альбо з афіцыйнай прашыўкі Samsung** (`SM-S942B` `EUX` праз `Bifrost` / `samloader` → `AP_*.tar.md5` → `super.img.lz4` → `system.img`).
3. **Запуск:** `./generate-carrier-db.py --update && ./build.sh` *(каталог `./firmware/` унесены ў `.gitignore` — файлы прашывак захоўвайце толькі лакальна).*
</details>

---

### Падзякі і выкарыстаныя напрацоўкі

**Уласная распрацоўка праекта:** Канцэпцыя аўтаматычнага запісу пастаянных **аператарскіх профіляў APN для IMS** (`Internet`, `IMS` з абаронай ад блакіроўкі `invalid P-CSCF` у 3G, `MMS`, `XCAP`) і пабудова базы `CARRIER_DB` шляхам супастаўлення базы Google Pixel з прашыўкай Samsung Galaxy S26 (на тым жа сямействе мадэмаў Shannon) з'яўляюцца аўтарскай распрацоўкай гэтага праекта.

У частцы лакальнага канала ADB і перавызначэнняў `CarrierConfig` праект абапіраецца на рашэнні адкрытых праектаў:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Аўтаномная архітэктура лакальнай пятлі Адладкі па Wi-Fi + `UiAutomation` і зборка праз `build.sh` без Gradle.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Перавызначэнне `CarrierConfig` на Pixel, падмена `ims.ims_user_agent_string`, бяспечныя сцягі `UiAutomation` для службаў спецыяльных магчымасцей і падтрымка Dual-SIM.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — Прывілеяваная `Instrumentation` (`--no-restart`), ключы абыходу праверак MMTEL/Entitlement на Android 14–17 і аўтавыдача дазволаў.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Аўтаматычны запуск Адладкі па Wi-Fi (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), аўтапрымяненне пры запуску па Wi-Fi (`JobScheduler`), ізаляваны рэжым на Android 12–13 і чытанне сцягоў `ICarrierConfigLoader`.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — Сцяг `--no-hidden-api-checks`, пераключальнік ViLTE, хуткі пераход у налады SIM і прымяненне да ўсіх SIM.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** і **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Убудаваны кліент ADB over TLS / SPAKE2 і доступ да схаваных API Android.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) і **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Спецыфікацыя эталонных профіляў **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) і агляд механізму рэзервовага VoLTE.

---

## Ліцэнзія

[MIT](./LICENSE) — заснавана на [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
